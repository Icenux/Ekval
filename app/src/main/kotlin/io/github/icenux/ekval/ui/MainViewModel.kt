package io.github.icenux.ekval.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.icenux.ekval.EkvalApp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.EngineConfig
import io.github.icenux.ekval.audio.dsp.EngineSpec
import io.github.icenux.ekval.audio.dsp.Listening
import io.github.icenux.ekval.audio.dsp.composeEngineConfig
import io.github.icenux.ekval.audio.engine.BackendState
import io.github.icenux.ekval.audio.engine.BuiltInKind
import io.github.icenux.ekval.data.model.BuiltInPreset
import io.github.icenux.ekval.data.model.OutputDevice
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Resolution
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.store.BackupFile
import io.github.icenux.ekval.data.store.BackupParts
import io.github.icenux.ekval.service.EqService
import io.github.icenux.ekval.sync.LocalNetwork
import io.github.icenux.ekval.sync.SyncAccount
import io.github.icenux.ekval.sync.SyncError
import io.github.icenux.ekval.ui.backup.BackupRead
import io.github.icenux.ekval.ui.backup.readBackupFile
import io.github.icenux.ekval.ui.backup.writeBackupFile
import io.github.icenux.ekval.ui.presets.PresetImport
import io.github.icenux.ekval.ui.presets.readPresetFile
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The state every screen works with. Profile edits are shown at once and written to the
 * settings in the background; while a slider moves, only the newest value is written.
 */
class MainViewModel(private val app: EkvalApp) : ViewModel() {
    private data class ProfileEdit(val output: OutputDevice, val profile: Profile)

    private val edit = MutableStateFlow<ProfileEdit?>(null)

    /** Null until the settings file has been read. */
    val settings: StateFlow<Settings?> = app.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val output: StateFlow<OutputDevice> = app.outputs.output
    val backend: StateFlow<BackendState> = app.backend.state
    val serviceStartedAt: StateFlow<Long?> = app.serviceStartedAt
    val volumePercent: StateFlow<Int> = app.volume.percent
    val builtInSupport: Set<BuiltInKind> get() = app.builtInSupport
    val engineSupported: Boolean get() = app.engineSupported
    val logLines: StateFlow<List<String>> = app.log.lines

    fun clearLog() = app.log.clear()

    /** Adds a line to the event log, for what goes wrong outside the service. */
    val logEvent: (String) -> Unit = app.log::add

    /** Writes the log to a file the user picked. */
    fun exportLog(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openOutputStream(uri)?.use { it.write(app.log.text().toByteArray()) } != null
                }.getOrDefault(false)
            }
            onDone(ok)
        }
    }

    /** The profile of the current output, including edits that are still being written. */
    val profile: StateFlow<Profile> = combine(settings, output, edit) { stored, output, edit ->
        if (edit != null && edit.output == output) edit.profile else stored?.profileFor(output) ?: Profile()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Profile())

    /** What the effect plays for [profile]: the curve on the EQ screen and the attenuator value come from it. */
    val engineConfig: StateFlow<EngineConfig> = combine(profile, settings, volumePercent) { profile, settings, volume ->
        composeEngineConfig(profile, spec(settings?.resolution ?: Resolution.BALANCED), listening = Listening(volume))
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, composeEngineConfig(Profile(), spec(Resolution.BALANCED)))

    init {
        viewModelScope.launch {
            edit.filterNotNull().collect { pending ->
                app.settings.update { it.withProfile(pending.output, pending.profile) }
                // Keep showing the edit until the stored settings carry it, so nothing flickers back.
                withTimeoutOrNull(SETTLE_TIMEOUT_MS) {
                    settings.first { it?.profileFor(pending.output) == pending.profile || edit.value !== pending }
                }
                edit.compareAndSet(pending, null)
            }
        }
    }

    /** The id of the preset last loaded or saved on the current output, if any. */
    val activePresetId: StateFlow<String?> = combine(settings, output) { stored, output ->
        stored?.activePresetFor(output)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Saves the current output's profile as a new preset, which becomes the output's active one. */
    fun savePreset(name: String, includeEffects: Boolean): Preset {
        val preset = Preset(UUID.randomUUID().toString(), name.trim(), profile.value, includeEffects)
        val device = output.value
        updateSettings { it.copy(presets = it.presets + preset).withActivePreset(device, preset.id) }
        return preset
    }

    /** Replaces the settings kept in preset [id] with the current output's profile. */
    fun overwritePreset(id: String, includeEffects: Boolean) {
        val current = profile.value
        val device = output.value
        updateSettings { settings ->
            settings.copy(
                presets = settings.presets.map {
                    if (it.id == id) it.copy(profile = current, includesEffects = includeEffects) else it
                }
            ).withActivePreset(device, id)
        }
    }

    /** Loads [preset] onto the current output. */
    fun loadPreset(preset: Preset) = load(preset.id) { preset.appliedTo(it) }

    fun loadBuiltIn(preset: BuiltInPreset) = load(preset.id) { preset.appliedTo(it) }

    /** Applies a preset to the current output, which remembers it as its active one. */
    private fun load(id: String, applied: (Profile) -> Profile) {
        val device = output.value
        editProfile(applied)
        updateSettings { it.withActivePreset(device, id) }
    }

    fun renamePreset(id: String, name: String) = updateSettings { settings ->
        settings.copy(presets = settings.presets.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    fun deletePreset(id: String) = updateSettings { it.withoutPreset(id) }

    /** Adds a preset from a file; an imported preset gets its own id so it never replaces another. */
    fun importPreset(uri: Uri, onResult: (PresetImport) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { readPresetFile(app.contentResolver, uri) }
            if (result is PresetImport.Added) {
                updateSettings { it.copy(presets = it.presets + result.preset.copy(id = UUID.randomUUID().toString())) }
            }
            onResult(result)
        }
    }

    val syncState = app.sync.state

    /** Checks [account] against its server; [onResult] gets null when it works. */
    fun testSync(account: SyncAccount, onResult: (SyncError?) -> Unit) {
        viewModelScope.launch { onResult(app.sync.test(account)) }
    }

    /** Whether [server] is in the local network and Android 17 must ask before the app reaches it. */
    fun mustAskLocalNetwork(server: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            onResult(withContext(Dispatchers.IO) { LocalNetwork.mustAsk(app, server) })
        }
    }

    /** Saves [account]; [onResult] gets false when the password could not be stored. */
    fun saveSync(account: SyncAccount, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(app.sync.save(account)) }
    }

    fun removeSync() {
        viewModelScope.launch { app.sync.remove() }
    }

    fun syncNow() {
        viewModelScope.launch { app.sync.runNow() }
    }

    /** Writes the [parts] of the settings the user chose to [uri]. */
    fun exportBackup(uri: Uri, parts: BackupParts, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val current = app.settings.settings.first()
            onDone(withContext(Dispatchers.IO) { writeBackupFile(app.contentResolver, uri, current, parts) })
        }
    }

    private val mutablePendingBackup = MutableStateFlow<BackupFile?>(null)

    /** A backup that was read and waits for the user to confirm the restore; kept here so a rotation keeps it. */
    val pendingBackup: StateFlow<BackupFile?> = mutablePendingBackup

    /** Reads a backup file; a readable one waits in [pendingBackup], else [onFailure] says why not. */
    fun readBackup(uri: Uri, onFailure: (BackupRead) -> Unit) {
        viewModelScope.launch {
            when (val read = withContext(Dispatchers.IO) { readBackupFile(app.contentResolver, uri) }) {
                is BackupRead.Ready -> mutablePendingBackup.value = read.backup
                else -> onFailure(read)
            }
        }
    }

    fun dismissBackup() {
        mutablePendingBackup.value = null
    }

    fun restoreBackup(backup: BackupFile) {
        mutablePendingBackup.value = null
        updateSettings { backup.restoreInto(it) }
    }

    /** The engine shape the current settings use; the precision setting reads its sample rate. */
    fun currentSpec(): EngineSpec = spec(settings.value?.resolution ?: Resolution.BALANCED)

    private fun spec(resolution: Resolution) =
        EngineSpec(sampleRate = app.outputs.sampleRate, frameDurationMs = resolution.frameDurationMs)

    /** Changes the profile of the current output. */
    fun editProfile(transform: (Profile) -> Profile) {
        edit.value = ProfileEdit(output.value, transform(profile.value))
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch { app.settings.update(transform) }
    }

    /** The main switch. Turning on starts the service, which stops itself when the switch goes off. */
    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            app.settings.update { it.copy(enabled = enabled) }
            if (enabled) EqService.startOrSwitchOff(app)
        }
    }

    private companion object {
        const val SETTLE_TIMEOUT_MS = 2_000L
    }
}
