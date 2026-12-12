package io.github.icenux.ekval.ui

/** Routes of every page. Each tab is a nested graph, so it keeps its own back stack. */
object Routes {
    const val EQ_TAB = "tab/eq"
    const val EFFECTS_TAB = "tab/effects"
    const val OUTPUTS_TAB = "tab/outputs"
    const val SETTINGS_TAB = "tab/settings"

    const val EQ = "eq"
    const val ATTENUATOR = "eq/attenuator"
    const val CORRECTION_PREVIEW = "eq/correction"
    const val PRESETS = "eq/presets"
    const val CATALOG = "eq/catalog"
    const val EFFECTS = "effects"
    const val PANORAMA = "effects/panorama"
    const val OUTPUTS = "outputs"
    const val SETTINGS = "settings"
    const val SERVICE = "settings/service"

    /** Pages can be opened from outside the app's own screens (notifications) through these links. */
    const val DEEP_LINK_BASE = "ekval://app/"
}
