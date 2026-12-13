package io.github.icenux.ekval.data.sync

import io.github.icenux.ekval.data.model.OutputType

/** The keys under which profiles and presets are stamped and synchronized one by one. */
object SyncKey {
    fun profile(output: OutputType): String = "profile:${output.name}"

    fun preset(id: String): String = "preset:$id"

    /** The output type of a profile key, or null for another key. */
    fun outputOf(key: String): OutputType? = key.removePrefix(PROFILE).takeIf { key.startsWith(PROFILE) }?.let { name ->
        OutputType.entries.firstOrNull { it.name == name }
    }

    /** The preset id of a preset key, or null for another key. */
    fun presetIdOf(key: String): String? = key.removePrefix(PRESET).takeIf { key.startsWith(PRESET) }

    private const val PROFILE = "profile:"
    private const val PRESET = "preset:"
}
