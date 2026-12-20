package io.github.icenux.ekval.ui.settings

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.os.LocaleList
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.icenux.ekval.BuildConfig
import io.github.icenux.ekval.R
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading
import org.json.JSONObject

private const val SOURCE_URL = "https://github.com/Icenux/Ekval"
private const val ISSUES_URL = "https://github.com/Icenux/Ekval/issues/new/choose"

internal fun Context.openUrl(url: String) {
    startSafely(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun AboutScreen(onBack: () -> Unit, onOpenLicences: () -> Unit) {
    val context = LocalContext.current
    SettingsPage(stringResource(R.string.about_title), onBack) {
        SectionCard {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(R.string.about_licence),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SectionCard {
            LinkRow(
                title = stringResource(R.string.about_source),
                subtitle = SOURCE_URL.removePrefix("https://"),
                icon = R.drawable.ic_share,
                onClick = { context.openUrl(SOURCE_URL) }
            )
            LinkRow(
                title = stringResource(R.string.about_report),
                subtitle = stringResource(R.string.about_report_subtitle),
                icon = R.drawable.ic_error,
                onClick = { context.openUrl(ISSUES_URL) }
            )
            LinkRow(
                title = stringResource(R.string.licences_title),
                subtitle = stringResource(R.string.licences_subtitle),
                icon = R.drawable.ic_info,
                onClick = onOpenLicences
            )
        }
        SectionHeading(stringResource(R.string.privacy_title))
        InfoCard(
            title = stringResource(R.string.privacy_nothing_sent_title),
            text = stringResource(R.string.privacy_nothing_sent_text),
            icon = R.drawable.ic_check
        )
        InfoCard(
            title = stringResource(R.string.privacy_backup_title),
            text = stringResource(R.string.privacy_backup_text)
        )
        InfoCard(
            title = stringResource(R.string.privacy_sync_title),
            text = stringResource(R.string.privacy_sync_text),
            icon = R.drawable.ic_cloud
        )
    }
}

/** One library of the build as the licence generator lists it. */
data class Library(val name: String, val version: String, val licences: List<String>, val website: String?)

/** Reads the list the build writes (see the AboutLibraries plugin in the app's build file). */
fun readLibraries(json: String): List<Library> {
    val root = JSONObject(json)
    val licences = root.optJSONObject("licenses")
    val libraries = root.getJSONArray("libraries")
    return (0 until libraries.length()).map { i ->
        val entry = libraries.getJSONObject(i)
        val ids = entry.optJSONArray("licenses")
        Library(
            name = entry.optString("name").ifBlank { entry.getString("uniqueId") },
            version = entry.optString("artifactVersion"),
            licences = (0 until (ids?.length() ?: 0)).map { j ->
                val id = ids!!.getString(j)
                licences?.optJSONObject(id)?.optString("name")?.takeIf { it.isNotBlank() } ?: id
            },
            website = entry.optString("website").takeIf { it.isNotBlank() }
        )
    }.sortedBy { it.name.lowercase() }
}

/** Material bundled with the app that is not a library of the build; the same as NOTICE. */
private val bundled = listOf(
    Library("Roboto", "", listOf("SIL Open Font License 1.1"), "https://fonts.google.com/specimen/Roboto"),
    Library("Material Symbols", "", listOf("Apache License 2.0"), "https://fonts.google.com/icons")
)

@Composable
fun LicencesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val libraries = remember {
        bundled +
            resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use {
                readLibraries(it.readText())
            }
    }
    SettingsPage(stringResource(R.string.licences_title), onBack) {
        SectionCard {
            libraries.forEach { library ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = library.website != null) { library.website?.let(context::openUrl) }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        if (library.version.isBlank()) library.name else "${library.name} ${library.version}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        library.licences.joinToString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** The languages the app is translated to; null follows the system. */
private val languages = listOf(null, "cs", "en", "de")

private fun languageLabel(tag: String?): Int = when (tag) {
    null -> R.string.language_system
    "cs" -> R.string.language_cs
    "de" -> R.string.language_de
    else -> R.string.language_en
}

/** The app's own language as Android stores it (also shown in the system's app settings). */
fun Context.appLanguage(): String? =
    getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language

@Composable
fun languageName(context: Context): String = stringResource(languageLabel(context.appLanguage()))

@Composable
fun LanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = context.appLanguage()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_title)) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                languages.forEach { tag ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = tag == current,
                                role = Role.RadioButton,
                                onClick = {
                                    // Android recreates the activity in the new language at once.
                                    context.getSystemService(LocaleManager::class.java).applicationLocales =
                                        if (tag ==
                                            null
                                        ) {
                                            LocaleList.getEmptyLocaleList()
                                        } else {
                                            LocaleList.forLanguageTags(tag)
                                        }
                                    onDismiss()
                                }
                            )
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = tag == current, onClick = null)
                        Text(stringResource(languageLabel(tag)), modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
    )
}
