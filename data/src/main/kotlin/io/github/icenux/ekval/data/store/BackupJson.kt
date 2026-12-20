package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.sanitized
import io.github.icenux.ekval.data.model.sanitizedOwn
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * A backup of the sound: the profiles of the four output types and the presets. It holds nothing
 * about devices and none of the app's other settings.
 */
@Serializable
data class BackupFile(
    val schemaVersion: Int = Settings.CURRENT_SCHEMA,
    val kind: String = KIND,
    val profiles: Map<OutputType, Profile> = emptyMap(),
    val presets: List<Preset> = emptyList()
) {
    /** [settings] with the profiles and presets of this backup; presets with another id are kept. */
    fun restoreInto(settings: Settings): Settings {
        val restored = presets.map { it.id }.toSet()
        return settings.copy(
            profiles = settings.profiles + profiles,
            presets = settings.presets.filterNot { it.id in restored } + presets
        )
    }

    companion object {
        const val KIND = "ekval-backup"
    }
}

/** Reads and writes backup files. */
object BackupJson {
    fun encode(settings: Settings): String = SettingsJson.format.encodeToString(
        BackupFile.serializer(),
        BackupFile(profiles = settings.profiles, presets = settings.presets)
    )

    /**
     * Reads a backup written by this or an older version of the app, with its values brought
     * within what the app can set ([sanitized], [sanitizedOwn]).
     *
     * @throws NewerSchemaException when the file comes from a newer version
     * @throws SerializationException when the text is not an Ekval backup
     */
    fun decode(text: String): BackupFile = decodeTagged(text, BackupFile.KIND) { tree ->
        SettingsJson.format.decodeFromJsonElement(BackupFile.serializer(), tree).let { backup ->
            backup.copy(
                profiles = backup.profiles.mapValues { it.value.sanitized() },
                presets = backup.presets.sanitizedOwn()
            )
        }
    }

    /** "ekval-backup-2026-12-12.json". */
    fun fileName(date: String): String = "ekval-backup-$date.json"
}
