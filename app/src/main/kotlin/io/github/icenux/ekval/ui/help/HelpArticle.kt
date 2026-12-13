package io.github.icenux.ekval.ui.help

import androidx.annotation.StringRes
import io.github.icenux.ekval.R
import java.text.Normalizer

/** The articles of the help, bundled with the app in every language. */
enum class HelpArticle(val id: String, @StringRes val title: Int, @StringRes val body: Int, val icon: Int) {
    START("start", R.string.help_start_title, R.string.help_start_body, R.drawable.ic_power_settings_new),
    ROOTLESS("rootless", R.string.help_rootless_title, R.string.help_rootless_body, R.drawable.ic_info),
    EQ("eq", R.string.help_eq_title, R.string.help_eq_body, R.drawable.ic_tune),
    EFFECTS("effects", R.string.help_effects_title, R.string.help_effects_body, R.drawable.ic_graphic_eq),
    OUTPUTS("outputs", R.string.help_outputs_title, R.string.help_outputs_body, R.drawable.ic_headphones),
    PRESETS("presets", R.string.help_presets_title, R.string.help_presets_body, R.drawable.ic_bookmark),
    BACKUP("backup", R.string.help_backup_title, R.string.help_backup_body, R.drawable.ic_cloud),
    TROUBLE("trouble", R.string.help_trouble_title, R.string.help_trouble_body, R.drawable.ic_error);

    companion object {
        fun of(id: String?): HelpArticle = entries.firstOrNull { it.id == id } ?: START
    }
}

/** Whether [query] appears in the title or text, ignoring case and accents. */
fun matches(title: String, body: String, query: String): Boolean {
    val wanted = fold(query.trim())
    return wanted.isEmpty() || fold(title).contains(wanted) || fold(body).contains(wanted)
}

private fun fold(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
