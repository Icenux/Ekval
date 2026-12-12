package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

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
     * Reads a preset written by this or an older version of the app.
     *
     * @throws NewerSchemaException when the file comes from a newer version
     * @throws SerializationException when the text is not an Ekval preset
     */
    fun decode(text: String): Preset {
        val tree = parseObject(text)
        checkVersion(tree)
        return try {
            SettingsJson.format.decodeFromJsonElement(PresetFile.serializer(), tree).preset
        } catch (e: IllegalArgumentException) {
            throw SerializationException("preset does not match the schema", e)
        }
    }

    private fun parseObject(text: String): JsonObject {
        val tree = try {
            SettingsJson.format.parseToJsonElement(text) as? JsonObject
        } catch (e: IllegalArgumentException) {
            throw SerializationException("not valid JSON", e)
        }
        if (tree?.get("kind")?.jsonPrimitive?.content !=
            PresetFile.KIND
        ) {
            throw SerializationException("not an Ekval preset")
        }
        return tree
    }

    private fun checkVersion(tree: JsonObject) {
        val version = try {
            tree["schemaVersion"]?.jsonPrimitive?.int ?: Settings.CURRENT_SCHEMA
        } catch (e: IllegalArgumentException) {
            throw SerializationException("schemaVersion must be a number", e)
        }
        if (version > Settings.CURRENT_SCHEMA) throw NewerSchemaException(version)
    }

    /** A file name for [name] that every system accepts. */
    fun fileName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().ifEmpty { "preset" }.take(MAX_NAME) + EXTENSION

    private const val MAX_NAME = 80
}
