package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.DeviceProfile
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.sanitized
import io.github.icenux.ekval.data.model.sanitizedFromFile
import io.github.icenux.ekval.data.model.sanitizedOwn
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * A backup of the sound: any of the profiles of the four output types, the profiles of Bluetooth
 * and USB devices by type and name (never their address), and the presets. A part the user left
 * out is null and absent from the file; restoring leaves that part of the phone as it is. It holds
 * none of the app's other settings.
 *
 * Apps that know only profiles and presets read such a file too: they ignore the devices, and a
 * part that is absent counts for them as empty, which a restore also leaves as it is.
 */
@Serializable
data class BackupFile(
    val schemaVersion: Int = Settings.CURRENT_SCHEMA,
    val kind: String = KIND,
    val profiles: Map<OutputType, Profile>? = null,
    val devices: List<DeviceProfile>? = null,
    val presets: List<Preset>? = null
) {
    /**
     * [settings] with the parts of this backup: its profiles replace the same output types, its
     * device profiles go to the devices of the same type and name ([Settings.withRestoredDevices]),
     * and its presets replace those with the same id while the others are kept.
     */
    fun restoreInto(settings: Settings): Settings {
        var result = settings
        profiles?.let { result = result.copy(profiles = result.profiles + it) }
        devices?.let { result = result.withRestoredDevices(it) }
        presets?.let { restoredPresets ->
            val restored = restoredPresets.map { it.id }.toSet()
            result = result.copy(presets = result.presets.filterNot { it.id in restored } + restoredPresets)
        }
        return result
    }

    companion object {
        const val KIND = "ekval-backup"
    }
}

/** Which parts of the settings go into a backup file. */
data class BackupParts(val outputs: Boolean = true, val devices: Boolean = false, val presets: Boolean = true) {
    val any: Boolean get() = outputs || devices || presets
}

/** Reads and writes backup files. */
object BackupJson {
    fun encode(settings: Settings, parts: BackupParts = BackupParts()): String {
        val backup = BackupFile(
            profiles = settings.profiles.takeIf { parts.outputs },
            devices = settings.namedDevices().takeIf { parts.devices },
            presets = settings.presets.takeIf { parts.presets }
        )
        val tree = SettingsJson.format.encodeToJsonElement(BackupFile.serializer(), backup).jsonObject
        // A part left out is absent from the file, not null.
        val present = JsonObject(tree.filterValues { it != JsonNull })
        return SettingsJson.format.encodeToString(JsonObject.serializer(), present)
    }

    /**
     * Reads a backup written by this or an older version of the app, with its values brought
     * within what the app can set ([sanitized], [sanitizedOwn], [sanitizedFromFile]).
     *
     * @throws NewerSchemaException when the file comes from a newer version
     * @throws SerializationException when the text is not an Ekval backup
     */
    fun decode(text: String): BackupFile = decodeTagged(text, BackupFile.KIND) { tree ->
        SettingsJson.format.decodeFromJsonElement(BackupFile.serializer(), tree).let { backup ->
            backup.copy(
                profiles = backup.profiles?.mapValues { it.value.sanitized() },
                devices = backup.devices?.sanitizedFromFile(),
                presets = backup.presets?.sanitizedOwn()
            )
        }
    }

    /** "ekval-backup-2026-12-12.json". */
    fun fileName(date: String): String = "ekval-backup-$date.json"
}
