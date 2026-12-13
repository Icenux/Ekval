package io.github.icenux.ekval

import android.app.Application
import io.github.icenux.ekval.audio.engine.BuiltInFactory
import io.github.icenux.ekval.audio.engine.BuiltInKind
import io.github.icenux.ekval.audio.engine.DynamicsProcessingEffect
import io.github.icenux.ekval.audio.engine.EffectBackend
import io.github.icenux.ekval.audio.engine.PlatformBuiltIns
import io.github.icenux.ekval.audio.output.OutputMonitor
import io.github.icenux.ekval.audio.output.VolumeMonitor
import io.github.icenux.ekval.audio.session.SessionRegistry
import io.github.icenux.ekval.data.store.SettingsStore
import io.github.icenux.ekval.engine.EngineController
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow

/** Holds the parts of the app that live as long as the process. */
class EkvalApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings: SettingsStore by lazy { SettingsStore.create(this, CoroutineScope(SupervisorJob() + Dispatchers.IO)) }
    val sessions = SessionRegistry()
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
            CoroutineScope(SupervisorJob() + audioThread),
            builtIns = BuiltInFactory(::PlatformBuiltIns)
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

    override fun onCreate() {
        super.onCreate()
        engine.start(scope)
    }
}

val android.content.Context.app: EkvalApp get() = applicationContext as EkvalApp
