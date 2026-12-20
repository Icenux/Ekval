package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.sanitized
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** One exported preset: the same model and schema version as the settings file. */
@Serializable
data class PresetFile(val schemaVersion: Int = Settings.CURRENT_SCHEMA, val kind: String = KIND, val preset: Preset) {
    companion object {
        const val KIND = "ekval-preset"
    }
}

/** Reads and writes exported presets. */
object PresetJson {
    /** File name ending used for shared and exported presets. */
    const val EXTENSION = ".ekval.json"

    fun encode(preset: Preset): String =
        SettingsJson.format.encodeToString(PresetFile.serializer(), PresetFile(preset = preset))

    /**
     * Reads a preset written by this or an older version of the app, with its values brought
     * within what the app can set ([sanitized]).
     *
     * @throws NewerSchemaException when the file comes from a newer version
     * @throws SerializationException when the text is not an Ekval preset
     */
    fun decode(text: String): Preset = decodeTagged(text, PresetFile.KIND) {
        SettingsJson.format.decodeFromJsonElement(PresetFile.serializer(), it).preset.sanitized()
    }

    /** A file name for [name] that every system accepts. */
    fun fileName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().ifEmpty { "preset" }.take(MAX_NAME) + EXTENSION

    private const val MAX_NAME = 80
}
