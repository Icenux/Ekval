package io.github.icenux.ekval.ui.catalog

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.catalog.CatalogEntry
import io.github.icenux.ekval.data.catalog.HeadphoneKind
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SubPage

/** Where users ask for headphones that are missing from the catalog. */
const val CATALOG_REQUEST_URL = "https://github.com/Icenux/Ekval/issues/new?template=headphones.yml"

private val HeadphoneKind.labelRes: Int
    get() = when (this) {
        HeadphoneKind.OVER_EAR -> R.string.catalog_over_ear
        HeadphoneKind.IN_EAR -> R.string.catalog_in_ear
        HeadphoneKind.EARBUD -> R.string.catalog_earbud
    }

/** The offline headphone catalog: search, filter by kind, and open a profile in the preview. */
@Composable
fun CatalogScreen(viewModel: MainViewModel, onBack: () -> Unit, onOpenPreview: () -> Unit) {
    LaunchedEffect(Unit) { viewModel.loadCatalog() }
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<HeadphoneKind?>(null) }
    val results = remember(catalog, query, kind) { catalog?.search(query, kind).orEmpty() }

    SubPage(title = stringResource(R.string.catalog_title), onBack = onBack) { modifier ->
        Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.catalog_search)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.catalog_clear))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                FilterChip(selected = kind == null, onClick = {
                    kind = null
                }, label = { Text(stringResource(R.string.catalog_all)) })
                for (option in HeadphoneKind.entries) {
                    FilterChip(
                        selected = kind == option,
                        onClick = { kind = if (kind == option) null else option },
                        label = { Text(stringResource(option.labelRes)) }
                    )
                }
            }
            val loaded = catalog
            if (loaded == null) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@Column
            }
            Text(
                pluralStringResource(R.plurals.catalog_count, results.size, results.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(0.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(results, key = { "${it.name}|${it.source}|${it.rig}" }) { entry ->
                    CatalogRow(entry, inUse = profile.correction?.name == entry.name) {
                        viewModel.previewCatalogEntry(entry)
                        onOpenPreview()
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                item { RequestCard(modifier = Modifier.padding(top = 16.dp)) }
                item { SourceNote(loaded.autoEqCommit) }
            }
        }
    }
}

@Composable
private fun CatalogRow(entry: CatalogEntry, inUse: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.name, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.catalog_measured_by, entry.measuredBy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (inUse) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = stringResource(R.string.preset_active),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** Asks users to request headphones that are missing, through the form in the repository. */
@Composable
private fun RequestCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier = modifier) {
        InfoCard(
            title = stringResource(R.string.catalog_request_title),
            text = stringResource(R.string.catalog_request_text),
            icon = R.drawable.ic_headphones
        )
        TextButton(
            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, CATALOG_REQUEST_URL.toUri())) },
            modifier = Modifier.padding(top = 4.dp)
        ) { Text(stringResource(R.string.catalog_request_action)) }
    }
}

@Composable
private fun SourceNote(commit: String) {
    SectionCard(modifier = Modifier.padding(top = 8.dp)) {
        Text(
            stringResource(R.string.catalog_source, commit.take(SHORT_COMMIT)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
    }
}

private const val SHORT_COMMIT = 7
