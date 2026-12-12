package io.github.icenux.ekval.ui.presets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.BuiltInPreset
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading
import io.github.icenux.ekval.ui.components.SubPage
import io.github.icenux.ekval.ui.components.SwitchRow

val BuiltInPreset.labelRes: Int
    get() = when (this) {
        BuiltInPreset.FLAT -> R.string.preset_flat
        BuiltInPreset.BASS -> R.string.preset_bass
        BuiltInPreset.TREBLE -> R.string.preset_treble
        BuiltInPreset.VOCAL -> R.string.preset_vocal
    }

private val BuiltInPreset.descriptionRes: Int
    get() = when (this) {
        BuiltInPreset.FLAT -> R.string.preset_flat_text
        BuiltInPreset.BASS -> R.string.preset_bass_text
        BuiltInPreset.TREBLE -> R.string.preset_treble_text
        BuiltInPreset.VOCAL -> R.string.preset_vocal_text
    }

/** Presets: the built-in ones, the user's own, saving the current sound, import and sharing. */
@Composable
fun PresetsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val presets = settings?.presets.orEmpty()
    val context = LocalContext.current

    var saving by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Preset?>(null) }
    var deleting by remember { mutableStateOf<Preset?>(null) }
    var confirmingLoad by remember { mutableStateOf<Preset?>(null) }
    var importResult by remember { mutableStateOf<PresetImport?>(null) }
    val shareTitle = stringResource(R.string.preset_share)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importPreset(uri) { importResult = it }
    }

    SubPage(title = stringResource(R.string.presets_title), onBack = onBack) { modifier ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.presets_target, stringResource(output.labelRes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { saving = true }) {
                    ButtonIcon(R.drawable.ic_save)
                    Text(stringResource(R.string.preset_save))
                }
                OutlinedButton(onClick = {
                    importResult = null
                    picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                }) {
                    ButtonIcon(R.drawable.ic_upload)
                    Text(stringResource(R.string.preset_import))
                }
            }
            ImportResultCard(importResult)

            SectionHeading(stringResource(R.string.presets_builtin))
            SectionCard {
                for (builtIn in BuiltInPreset.entries) {
                    PresetRow(
                        name = stringResource(builtIn.labelRes),
                        subtitle = stringResource(builtIn.descriptionRes),
                        active = builtIn.appliedTo(profile) == profile,
                        onLoad = { viewModel.loadBuiltIn(builtIn) }
                    )
                }
            }

            SectionHeading(stringResource(R.string.presets_own))
            if (presets.isEmpty()) {
                InfoCard(
                    title = stringResource(R.string.presets_empty_title),
                    text = stringResource(R.string.presets_empty_text),
                    icon = R.drawable.ic_bookmark
                )
            } else {
                SectionCard {
                    for (preset in presets) {
                        PresetRow(
                            name = preset.name,
                            subtitle = presetSummary(preset),
                            active = preset.appliedTo(profile) == profile,
                            onLoad = {
                                if (preset.changesCorrection(
                                        profile
                                    )
                                ) {
                                    confirmingLoad = preset
                                } else {
                                    viewModel.loadPreset(preset)
                                }
                            },
                            onRename = { renaming = preset },
                            onShare = { context.startActivity(sharePresetIntent(context, preset, shareTitle)) },
                            onDelete = { deleting = preset }
                        )
                    }
                }
            }
        }
    }

    if (saving) {
        SaveDialog(
            suggestedName = stringResource(
                R.string.preset_default_name,
                stringResource(output.labelRes),
                presets.size + 1
            ),
            onSave = { name, effects ->
                viewModel.savePreset(name, effects)
                saving = false
            },
            onDismiss = { saving = false }
        )
    }
    renaming?.let { preset ->
        NameDialog(
            title = stringResource(R.string.preset_rename),
            initial = preset.name,
            confirm = stringResource(R.string.preset_rename_confirm),
            onConfirm = {
                viewModel.renamePreset(preset.id, it)
                renaming = null
            },
            onDismiss = { renaming = null }
        )
    }
    deleting?.let { preset ->
        ConfirmDialog(
            title = stringResource(R.string.preset_delete_title, preset.name),
            text = stringResource(R.string.preset_delete_text),
            confirm = stringResource(R.string.preset_delete),
            onConfirm = {
                viewModel.deletePreset(preset.id)
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }
    confirmingLoad?.let { preset ->
        ConfirmDialog(
            title = stringResource(R.string.preset_load_title, preset.name),
            text = correctionChange(preset.profile, profile),
            confirm = stringResource(R.string.preset_load),
            onConfirm = {
                viewModel.loadPreset(preset)
                confirmingLoad = null
            },
            onDismiss = { confirmingLoad = null }
        )
    }
}

@Composable
private fun ButtonIcon(@DrawableRes icon: Int) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
}

@Composable
private fun ImportResultCard(result: PresetImport?) {
    when (result) {
        null -> Unit

        is PresetImport.Added -> InfoCard(
            title = stringResource(R.string.preset_imported, result.preset.name),
            text = stringResource(R.string.preset_imported_text),
            icon = R.drawable.ic_check
        )

        PresetImport.Newer -> InfoCard(
            title = stringResource(R.string.preset_import_failed),
            text = stringResource(R.string.preset_import_newer),
            icon = R.drawable.ic_error,
            error = true
        )

        PresetImport.Invalid -> InfoCard(
            title = stringResource(R.string.preset_import_failed),
            text = stringResource(R.string.preset_import_invalid),
            icon = R.drawable.ic_error,
            error = true
        )
    }
}

/** "Correction: Model · 10 bands · with effects" */
@Composable
private fun presetSummary(preset: Preset): String {
    val parts = mutableListOf(
        preset.profile.correction?.let { stringResource(R.string.preset_with_correction, it.name) }
            ?: stringResource(R.string.preset_without_correction),
        pluralStringResource(
            R.plurals.preset_bands,
            preset.profile.postEq.bands.count,
            preset.profile.postEq.bands.count
        )
    )
    if (preset.includesEffects) parts += stringResource(R.string.preset_with_effects)
    return parts.joinToString(" · ")
}

@Composable
private fun correctionChange(incoming: Profile, current: Profile): String {
    val from = current.correction?.name
    val to = incoming.correction?.name
    return when {
        from == null -> stringResource(R.string.preset_load_adds, to.orEmpty())
        to == null -> stringResource(R.string.preset_load_removes, from)
        else -> stringResource(R.string.preset_load_replaces, from, to)
    }
}

@Composable
private fun PresetRow(
    name: String,
    subtitle: String,
    active: Boolean,
    onLoad: () -> Unit,
    onRename: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onLoad)
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (active) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = stringResource(R.string.preset_active),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
        if (onRename != null && onShare != null && onDelete != null) {
            PresetMenu(onRename, onShare, onDelete)
        }
    }
}

@Composable
private fun PresetMenu(onRename: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.preset_actions))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            MenuItem(R.string.preset_rename, R.drawable.ic_edit) {
                open = false
                onRename()
            }
            MenuItem(R.string.preset_share, R.drawable.ic_share) {
                open = false
                onShare()
            }
            MenuItem(R.string.preset_delete, R.drawable.ic_delete) {
                open = false
                onDelete()
            }
        }
    }
}

@Composable
private fun MenuItem(label: Int, @DrawableRes icon: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        onClick = onClick
    )
}

@Composable
private fun SaveDialog(suggestedName: String, onSave: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(suggestedName) }
    var effects by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preset_save_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.preset_save_text), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME) },
                    label = { Text(stringResource(R.string.preset_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SwitchRow(
                    title = stringResource(R.string.preset_include_effects),
                    subtitle = stringResource(R.string.preset_include_effects_text),
                    checked = effects,
                    onCheckedChange = { effects = it }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, effects) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.preset_save_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        modifier = Modifier.widthIn(max = 560.dp)
    )
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(MAX_NAME) },
                label = { Text(stringResource(R.string.preset_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

private const val MAX_NAME = 60
