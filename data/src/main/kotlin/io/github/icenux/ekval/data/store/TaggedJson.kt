package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.Settings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/**
 * Parses an exported file and checks that it is of [kind] and not from a newer version.
 *
 * @throws NewerSchemaException when the file comes from a newer version
 * @throws SerializationException when the text is not JSON of [kind]
 */
internal fun parseTagged(text: String, kind: String): JsonObject {
    val tree = try {
        SettingsJson.format.parseToJsonElement(text) as? JsonObject
    } catch (e: IllegalArgumentException) {
        throw SerializationException("not valid JSON", e)
    }
    if (tree?.get("kind")?.jsonPrimitive?.content != kind) throw SerializationException("not an Ekval $kind file")
    val version = try {
        tree["schemaVersion"]?.jsonPrimitive?.int ?: Settings.CURRENT_SCHEMA
    } catch (e: IllegalArgumentException) {
        throw SerializationException("schemaVersion must be a number", e)
    }
    if (version > Settings.CURRENT_SCHEMA) throw NewerSchemaException(version)
    return tree
}
