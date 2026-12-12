package io.github.icenux.ekval.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.icenux.ekval.EkvalApp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.EngineConfig
import io.github.icenux.ekval.audio.dsp.EngineSpec
import io.github.icenux.ekval.audio.dsp.composeEngineConfig
import io.github.icenux.ekval.audio.engine.BackendState
import io.github.icenux.ekval.data.autoeq.ImportError
import io.github.icenux.ekval.data.autoeq.ImportException
import io.github.icenux.ekval.data.catalog.Catalog
import io.github.icenux.ekval.data.catalog.CatalogEntry
import io.github.icenux.ekval.data.model.BuiltInPreset
import io.github.icenux.ekval.data.model.Correction
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Resolution
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.service.EqService
import io.github.icenux.ekval.ui.eq.CorrectionCandidate
import io.github.icenux.ekval.ui.eq.CorrectionFormat
import io.github.icenux.ekval.ui.eq.readCorrectionFile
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
    private data class ProfileEdit(val output: OutputType, val profile: Profile)

    private val edit = MutableStateFlow<ProfileEdit?>(null)

    /** Null until the settings file has been read. */
    val settings: StateFlow<Settings?> = app.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val output: StateFlow<OutputType> = app.outputs.output
    val backend: StateFlow<BackendState> = app.backend.state
    val serviceStartedAt: StateFlow<Long?> = app.serviceStartedAt

    /** The profile of the current output, including edits that are still being written. */
    val profile: StateFlow<Profile> = combine(settings, output, edit) { stored, output, edit ->
        if (edit != null && edit.output == output) edit.profile else stored?.profileFor(output) ?: Profile()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Profile())

    /** What the effect plays for [profile]: the curve on the EQ screen and the attenuator value come from it. */
    val engineConfig: StateFlow<EngineConfig> = combine(profile, settings) { profile, settings ->
        composeEngineConfig(profile, spec(settings?.resolution ?: Resolution.BALANCED))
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

    /** A headphone correction shown in the preview before it is applied. */
    val candidate = MutableStateFlow<CorrectionCandidate?>(null)

    /** Why the last picked file could not be imported; cleared when the message is dismissed. */
    val importError = MutableStateFlow<ImportError?>(null)

    /** Reads a correction file. On success the preview shows it and [onReady] runs. */
    fun importCorrection(uri: Uri, onReady: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { readCorrectionFile(app.contentResolver, uri) }
                .onSuccess {
                    importError.value = null
                    candidate.value = it.copy(name = it.name.ifBlank { app.getString(R.string.import_unnamed) })
                    onReady()
                }
                .onFailure { importError.value = (it as? ImportException)?.error ?: ImportError.UNKNOWN_FORMAT }
        }
    }

    /** Puts the candidate's correction into the current output's pre-EQ. */
    fun applyCandidate() {
        val chosen = candidate.value ?: return
        editProfile { it.copy(correction = Correction(name = chosen.name, source = chosen.source)) }
        candidate.value = null
    }

    /** The headphone catalog, read from the app's assets the first time it is needed. */
    val catalog = MutableStateFlow<Catalog?>(null)

    fun loadCatalog() {
        if (catalog.value != null) return
        viewModelScope.launch {
            catalog.value = withContext(Dispatchers.IO) { app.assets.open(Catalog.ASSET).use { Catalog.read(it) } }
        }
    }

    /** Shows a catalog entry in the correction preview, with both of its formats. */
    fun previewCatalogEntry(entry: CatalogEntry) {
        candidate.value = CorrectionCandidate(
            name = entry.name,
            sources = mapOf(CorrectionFormat.PARAMETRIC to entry.parametric, CorrectionFormat.GRAPHIC to entry.graphic)
        )
    }

    /** Saves the current output's profile as a new preset and returns it. */
    fun savePreset(name: String, includeEffects: Boolean): Preset {
        val preset = Preset(UUID.randomUUID().toString(), name.trim(), profile.value, includeEffects)
        updateSettings { it.copy(presets = it.presets + preset) }
        return preset
    }

    /** Loads [preset] onto the current output. */
    fun loadPreset(preset: Preset) = editProfile { preset.appliedTo(it) }

    fun loadBuiltIn(preset: BuiltInPreset) = editProfile { preset.appliedTo(it) }

    fun renamePreset(id: String, name: String) = updateSettings { settings ->
        settings.copy(presets = settings.presets.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    fun deletePreset(id: String) = updateSettings { settings ->
        settings.copy(
            presets = settings.presets.filterNot {
                it.id ==
                    id
            }
        )
    }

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

    /** The engine shape the current settings use; the preview realises corrections with it. */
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
            if (enabled) EqService.start(app)
        }
    }

    /** Looks at the output again; the service follows it on its own, the app does when it comes to the front. */
    fun refreshOutput() = app.outputs.refresh()

    private companion object {
        const val SETTLE_TIMEOUT_MS = 2_000L
    }
}
