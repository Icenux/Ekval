package io.github.icenux.ekval.data.sync

import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.sanitized
import io.github.icenux.ekval.data.model.sanitizedOwn
import io.github.icenux.ekval.data.store.SettingsJson
import io.github.icenux.ekval.data.store.decodeTagged
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * What a sync server holds: the profiles and presets with the time each last changed, and the
 * times of deletions. It holds nothing about devices: no device profiles and no device names.
 */
@Serializable
data class SyncFile(
    val schemaVersion: Int = Settings.CURRENT_SCHEMA,
    val kind: String = KIND,
    val profiles: Map<OutputType, Profile> = emptyMap(),
    val presets: List<Preset> = emptyList(),
    val changes: Map<String, Long> = emptyMap(),
    val removed: Map<String, Long> = emptyMap()
) {
    /**
     * Holds the same items with the same times as [other]. The order of the presets does not
     * count: every phone keeps its own, and comparing it would make two phones rewrite the file
     * on every sync.
     */
    fun sameItemsAs(other: SyncFile): Boolean =
        copy(presets = presets.sortedBy { it.id }) == other.copy(presets = other.presets.sortedBy { it.id })

    companion object {
        const val KIND = "ekval-sync"

        fun of(settings: Settings) = SyncFile(
            profiles = settings.profiles,
            presets = settings.presets,
            changes = settings.changes,
            removed = settings.removed
        )

        fun encode(file: SyncFile): String = SettingsJson.format.encodeToString(serializer(), file)

        /**
         * The file with its values brought within what the app can set ([Profile.sanitized],
         * [io.github.icenux.ekval.data.model.sanitizedOwn]).
         *
         * @throws io.github.icenux.ekval.data.store.NewerSchemaException when a newer app wrote it
         * @throws SerializationException when the text is not an Ekval sync file
         */
        fun decode(text: String): SyncFile = decodeTagged(text, KIND) { tree ->
            SettingsJson.format.decodeFromJsonElement(serializer(), tree).let { file ->
                file.copy(
                    profiles = file.profiles.mapValues { it.value.sanitized() },
                    presets = file.presets.sanitizedOwn()
                )
            }
        }
    }
}

/**
 * Merges [remote] into these settings item by item: for every profile and preset, the side that
 * changed or deleted it last wins. On a tie the local side stays. Everything that is not a profile
 * or a preset stays as it is here.
 *
 * The result is then [prunedAt] [now], so the phone and, once it is written back, the server
 * forget deletion records older than [DELETION_KEPT_MS].
 */
fun Settings.mergedWith(remote: SyncFile, now: Long): Settings {
    val local = SyncFile.of(this)
    val keys = local.changes.keys + local.removed.keys + remote.changes.keys + remote.removed.keys +
        items().keys + remote.items().keys
    val profiles = profiles.toMutableMap()
    val presets = presets.toMutableList()
    val changes = changes.toMutableMap()
    val removed = removed.toMutableMap()
    for (key in keys) {
        if (local.lastEvent(key) >= remote.lastEvent(key)) continue
        val deletedAt = remote.removed[key]
        val item = remote.items()[key]
        if (deletedAt != null && item == null) {
            removeItem(key, profiles, presets)
            removed[key] = deletedAt
            changes.remove(key)
        } else if (item != null) {
            putItem(key, item, profiles, presets)
            changes[key] = remote.changes[key] ?: 0L
            removed.remove(key)
        }
    }
    return copy(profiles = profiles, presets = presets, changes = changes, removed = removed).prunedAt(now)
}

/**
 * How long a deletion record is kept: 180 days. A record only has to outlive the time until every
 * other phone has synced once. The price: a phone that has not synced for longer than this still
 * holds the item with its older change time, and as nothing says any more that it was deleted,
 * its next sync brings the deleted item back to all phones.
 */
const val DELETION_KEPT_MS = 180L * 24 * 60 * 60 * 1000

/**
 * These settings without deletion records older than [DELETION_KEPT_MS] at [now], and without
 * change times of items that are not here and were not deleted. Such orphans come from items that
 * were dropped while reading a file, for example presets past the limit; they would otherwise be
 * carried from sync to sync. A record stamped after [now] by a phone whose clock is ahead stays.
 */
fun Settings.prunedAt(now: Long): Settings {
    val present = items().keys
    val kept = removed.filterValues { now - it <= DELETION_KEPT_MS }
    val stamped = changes.filterKeys { it in present || it in kept }
    return if (kept == removed && stamped == changes) this else copy(changes = stamped, removed = kept)
}

/** When [key] last changed or was deleted here; an item that was never stamped counts as oldest. */
private fun SyncFile.lastEvent(key: String): Long = maxOf(changes[key] ?: -1L, removed[key] ?: -1L)

private fun SyncFile.items(): Map<String, Any> =
    profiles.entries.associate { (output, profile) -> SyncKey.profile(output) to profile } +
        presets.associateBy { SyncKey.preset(it.id) }

private fun removeItem(key: String, profiles: MutableMap<OutputType, Profile>, presets: MutableList<Preset>) {
    SyncKey.outputOf(key)?.let { profiles.remove(it) }
    SyncKey.presetIdOf(key)?.let { id -> presets.removeAll { it.id == id } }
}

private fun putItem(key: String, item: Any, profiles: MutableMap<OutputType, Profile>, presets: MutableList<Preset>) {
    val output = SyncKey.outputOf(key)
    if (output != null && item is Profile) profiles[output] = item
    if (item is Preset) {
        val index = presets.indexOfFirst { it.id == item.id }
        if (index >= 0) presets[index] = item else presets += item
    }
}
