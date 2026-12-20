package io.github.icenux.ekval

import android.app.Application
import android.content.Context
import android.provider.Settings
import android.util.Log
import io.github.icenux.ekval.audio.engine.BuiltInFactory
import io.github.icenux.ekval.audio.engine.BuiltInKind
import io.github.icenux.ekval.audio.engine.DynamicsProcessingEffect
import io.github.icenux.ekval.audio.engine.EffectBackend
import io.github.icenux.ekval.audio.engine.PlatformBuiltIns
import io.github.icenux.ekval.audio.output.OutputMonitor
import io.github.icenux.ekval.audio.output.VolumeMonitor
import io.github.icenux.ekval.audio.session.FileSessionStore
import io.github.icenux.ekval.audio.session.SessionRegistry
import io.github.icenux.ekval.data.store.SettingsStore
import io.github.icenux.ekval.engine.EngineController
import io.github.icenux.ekval.log.EventLog
import io.github.icenux.ekval.service.PackageReceiver
import io.github.icenux.ekval.sync.SyncController
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Holds the parts of the app that live as long as the process. */
class EkvalApp : Application() {
    /** Writes what escaped a coroutine to the log, by kind only, instead of ending the process. */
    private val unexpected = CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "unexpected error", e)
        log.add("unexpected error: ${e.javaClass.simpleName}")
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + unexpected)
    val settings: SettingsStore by lazy { SettingsStore.create(this, CoroutineScope(SupervisorJob() + Dispatchers.IO)) }

    /** Kept outside the backup: the session ids mean nothing after a restart or on another device. */
    val sessions: SessionRegistry by lazy {
        val writer = Executors.newSingleThreadExecutor { Thread(it, "ekval-sessions") }
        SessionRegistry(FileSessionStore(File(noBackupFilesDir, "sessions"), bootMarker(), writer))
    }
    val outputs: OutputMonitor by lazy { OutputMonitor(this) }
    val volume: VolumeMonitor by lazy { VolumeMonitor(this) }

    /** The effects built into Android that this device has; asked once per process. */
    val builtInSupport: Set<BuiltInKind> by lazy { BuiltInKind.supported() }

    /** True while the foreground service holds the effects. */
    val serviceRunning = MutableStateFlow(false)

    /** When the running service started, in milliseconds since the epoch; null while it is stopped. */
    val serviceStartedAt = MutableStateFlow<Long?>(null)

    /** Every call into the platform effects happens on this one thread. */
    private val audioThread = Executors.newSingleThreadExecutor { Thread(it, "ekval-audio") }.asCoroutineDispatcher()

    val backend: EffectBackend by lazy {
        EffectBackend(
            DynamicsProcessingEffect.Factory,
            CoroutineScope(SupervisorJob() + audioThread + unexpected),
            builtIns = BuiltInFactory(::PlatformBuiltIns),
            supportedBuiltIns = { builtInSupport }
        )
    }

    val engine: EngineController by lazy {
        EngineController(
            settings = settings.settings,
            output = outputs.output,
            announcedSessions = sessions.sessions,
            serviceRunning = serviceRunning,
            volumePercent = volume.percent,
            sampleRate = { outputs.sampleRate },
            backend = backend
        )
    }

    /** What the service and the effect did; see [EventLog]. */
    val log: EventLog by lazy { EventLog(File(filesDir, "events.log")) }

    /** The WebDAV sync of profiles and presets. */
    val sync: SyncController by lazy { SyncController(this, settings, log) }

    /** The device has the platform effect the app needs. */
    val engineSupported: Boolean by lazy { DynamicsProcessingEffect.supported() }

    override fun onCreate() {
        super.onCreate()
        engine.start(scope)
        // Package broadcasts reach only receivers registered at run time, and only while the process lives.
        registerReceiver(PackageReceiver(), PackageReceiver.filter(), Context.RECEIVER_NOT_EXPORTED)
        recordEvents()
        adoptWaitingDevices()
        sync.start(scope)
    }

    /**
     * A Bluetooth or USB device that plays for the first time keeps the profile a restored backup
     * holds for its type and name. Nothing about it goes to the log.
     */
    private fun adoptWaitingDevices() {
        scope.launch {
            combine(settings.settings, outputs.output) { stored, output ->
                output.takeIf { stored.waitingFor(it) != null }
            }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { device -> settings.update { it.adoptingWaiting(device) } }
        }
    }

    /** Writes the changes of service, output, sessions and effect to the log. */
    private fun recordEvents() {
        scope.launch {
            serviceRunning.drop(1).collect { log.add(if (it) "service started" else "service stopped") }
        }
        scope.launch {
            // The type only: the log never names a device.
            outputs.output.map { it.type }.distinctUntilChanged().collect { log.add("output: ${it.name.lowercase()}") }
        }
        scope.launch {
            backend.state.map { Triple(it.attachedCount, it.sessions.size - it.attachedCount, it.lastError) }
                .distinctUntilChanged()
                .drop(1)
                .collect { (attached, failed, error) ->
                    log.add(
                        "effect: attached to $attached, failed on $failed" + (error?.let { "; last error: $it" } ?: "")
                    )
                }
        }
        scope.launch {
            backend.state.map { it.refusedBuiltIns }.distinctUntilChanged().drop(1).collect { refused ->
                if (refused.isNotEmpty()) {
                    log.add(
                        "refused built-in effects: ${refused.joinToString {
                            it.name.lowercase()
                        }}"
                    )
                }
            }
        }
    }
}

/** Changes with every start of the device, or null where the system does not count them. */
private fun Context.bootMarker(): String? =
    Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }?.let { "boot $it" }

private const val TAG = "EkvalApp"

val Context.app: EkvalApp get() = applicationContext as EkvalApp
