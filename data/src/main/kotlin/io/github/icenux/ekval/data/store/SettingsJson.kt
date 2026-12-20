package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.sanitized
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/** The file was written by a newer version of the app than this one understands. */
class NewerSchemaException(val found: Int) : SerializationException("settings schema $found is newer than supported")

/** The one JSON format shared by the settings file, exported presets and backups. */
object SettingsJson {
    val format = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(settings: Settings): String =
        format.encodeToString(Settings.serializer(), settings.copy(schemaVersion = Settings.CURRENT_SCHEMA))

    /**
     * Reads settings written by this or an older version of the app, with the values of profiles
     * and presets brought within what the app can set.
     *
     * @throws NewerSchemaException when the text comes from a newer version
     * @throws SerializationException when the text is not valid settings
     */
    fun decode(text: String): Settings {
        val tree = parse(text)
        val version = versionOf(tree)
        if (version > Settings.CURRENT_SCHEMA) throw NewerSchemaException(version)
        return try {
            format.decodeFromJsonElement(Settings.serializer(), tree)
                .copy(schemaVersion = Settings.CURRENT_SCHEMA)
                .sanitized()
        } catch (e: IllegalArgumentException) {
            throw SerializationException("settings do not match the schema", e)
        }
    }

    private fun parse(text: String): JsonObject {
        val element = try {
            format.parseToJsonElement(text)
        } catch (e: IllegalArgumentException) {
            throw SerializationException("not valid JSON", e)
        }
        return element as? JsonObject ?: throw SerializationException("settings must be a JSON object")
    }

    private fun versionOf(tree: JsonObject): Int = try {
        tree["schemaVersion"]?.jsonPrimitive?.int ?: Settings.CURRENT_SCHEMA
    } catch (e: IllegalArgumentException) {
        throw SerializationException("schemaVersion must be a number", e)
    }
}
