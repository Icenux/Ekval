package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.Settings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Parses an exported file and checks that it is of [kind] and not from a newer version. Whatever
 * shape the text has, the only failures are these two exceptions.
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
    // Only a primitive has content: asking any other element for it throws IllegalArgumentException.
    val tag = tree?.get("kind") as? JsonPrimitive
    if (tree == null || tag?.content != kind) throw SerializationException("not an Ekval $kind file")
    val field = tree["schemaVersion"]
    val version = if (field == null) {
        Settings.CURRENT_SCHEMA
    } else {
        (field as? JsonPrimitive)?.intOrNull ?: throw SerializationException("schemaVersion must be a number")
    }
    if (version > Settings.CURRENT_SCHEMA) throw NewerSchemaException(version)
    return tree
}

/**
 * Parses a file of [kind] with [parseTagged] and decodes it with [decode]; a tree that does not
 * match the model also ends as a [SerializationException].
 */
internal inline fun <T> decodeTagged(text: String, kind: String, decode: (JsonObject) -> T): T {
    val tree = parseTagged(text, kind)
    return try {
        decode(tree)
    } catch (e: IllegalArgumentException) {
        throw SerializationException("$kind does not match the schema", e)
    }
}
