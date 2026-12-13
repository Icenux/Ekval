package io.github.icenux.ekval.data.sync

import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Settings

/** Every profile and preset of these settings by its sync key. */
internal fun Settings.items(): Map<String, Any> =
    profiles.entries.associate { (output, profile) -> SyncKey.profile(output) to profile } +
        presets.associateBy { SyncKey.preset(it.id) }

/**
 * These settings with the time of every profile or preset that differs from [before] set to [now]:
 * a changed or added item gets a change time, a deleted one a deletion record.
 */
fun Settings.stampedSince(before: Settings, now: Long): Settings {
    val old = before.items()
    val new = items()
    if (old == new) return this
    val changes = changes.toMutableMap()
    val removed = removed.toMutableMap()
    for ((key, item) in new) {
        if (old[key] != item) {
            changes[key] = now
            removed.remove(key)
        }
    }
    for (key in old.keys - new.keys) {
        removed[key] = now
        changes.remove(key)
    }
    return copy(changes = changes, removed = removed)
}
