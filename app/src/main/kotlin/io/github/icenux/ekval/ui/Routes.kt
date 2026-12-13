package io.github.icenux.ekval.ui

/** Routes of every page. Each tab is a nested graph, so it keeps its own back stack. */
object Routes {
    const val EQ_TAB = "tab/eq"
    const val EFFECTS_TAB = "tab/effects"
    const val OUTPUTS_TAB = "tab/outputs"
    const val SETTINGS_TAB = "tab/settings"

    const val EQ = "eq"
    const val ATTENUATOR = "eq/attenuator"
    const val PRESETS = "eq/presets"
    const val EFFECTS = "effects"
    const val PANORAMA = "effects/panorama"
    const val COMPRESSOR = "effects/compressor"
    const val DYNAMIC_EQ = "effects/dynamic-eq"
    const val BASS_TUNER = "effects/bass-tuner"
    const val EQUAL_LOUDNESS = "effects/equal-loudness"
    const val BASS_BOOST = "effects/bass-boost"
    const val LOUDNESS = "effects/loudness"
    const val CLARITY = "effects/clarity"
    const val REVERB = "effects/reverb"
    const val VIRTUALIZER = "effects/virtualizer"
    const val OUTPUTS = "outputs"
    const val SETTINGS = "settings"
    const val SERVICE = "settings/service"
    const val COMPATIBILITY = "settings/compatibility"
    const val PERMISSIONS = "settings/permissions"
    const val LOG = "settings/log"
    const val ABOUT = "settings/about"
    const val LICENCES = "settings/licences"
    const val HELP = "settings/help"
    const val BACKUP = "settings/backup"
    const val HELP_ARTICLE = "settings/help/{id}"

    fun helpArticle(id: String) = "settings/help/$id"

    /** Pages can be opened from outside the app's own screens (notifications) through these links. */
    const val DEEP_LINK_BASE = "ekval://app/"
}
