package io.github.icenux.ekval.ui.help

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.settings.SettingsPage
import io.github.icenux.ekval.ui.settings.openUrl

/** Opens a help article from anywhere in the app; provided by the navigation. */
val LocalHelpNavigator = staticCompositionLocalOf<(HelpArticle) -> Unit> { {} }

private const val ISSUES_URL = "https://github.com/Icenux/Ekval/issues/new/choose"

@Composable
fun HelpScreen(onBack: () -> Unit, onOpenArticle: (HelpArticle) -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var query by rememberSaveable { mutableStateOf("") }
    SettingsPage(stringResource(R.string.help_title), onBack) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.help_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        val found = HelpArticle.entries.filter {
            matches(resources.getString(it.title), resources.getString(it.body), query)
        }
        if (found.isEmpty()) {
            Text(
                stringResource(R.string.help_no_results, query.trim()),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            SectionCard {
                found.forEach { article ->
                    LinkRow(
                        title = stringResource(article.title),
                        subtitle = null,
                        icon = article.icon,
                        onClick = { onOpenArticle(article) }
                    )
                }
            }
        }
        OutlinedButton(onClick = { context.openUrl(ISSUES_URL) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.help_report))
        }
    }
}

@Composable
fun HelpArticleScreen(article: HelpArticle, onBack: () -> Unit) {
    SettingsPage(stringResource(article.title), onBack) {
        Text(stringResource(article.body), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The short help of one page in a bottom sheet, with a way into the full article. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextHelp(title: String, @StringRes text: Int, onOpenArticle: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.help_about_effect, title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = onOpenArticle) { Text(stringResource(R.string.help_open_article)) }
        }
    }
}
