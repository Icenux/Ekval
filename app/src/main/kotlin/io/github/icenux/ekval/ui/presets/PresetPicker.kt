package io.github.icenux.ekval.ui.presets

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.BuiltInPreset
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.SwitchRow
import io.github.icenux.ekval.ui.settings.startSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val BuiltInPreset.labelRes: Int
    get() = when (this) {
        BuiltInPreset.FLAT -> R.string.preset_flat
        BuiltInPreset.BASS -> R.string.preset_bass
        BuiltInPreset.TREBLE -> R.string.preset_treble
        BuiltInPreset.VOCAL -> R.string.preset_vocal
        BuiltInPreset.NIGHT -> R.string.compressor_night
    }

/** The preset the picker names, and whether the sound has changed since it was loaded or saved. */
data class PickerState(val id: String?, val modified: Boolean)

/**
 * The preset last loaded or saved on the output, else the first one the sound matches exactly.
 * A preset that no longer exists names nothing.
 */
internal fun pickerState(activeId: String?, presets: List<Preset>, profile: Profile): PickerState {
    val builtIn = BuiltInPreset.entries.firstOrNull { it.id == activeId }
    val own = presets.firstOrNull { it.id == activeId }
    return when {
        builtIn != null -> PickerState(builtIn.id, builtIn.appliedTo(profile) != profile)

        own != null -> PickerState(own.id, own.appliedTo(profile) != profile)

        else -> PickerState(
            BuiltInPreset.entries.firstOrNull { it.appliedTo(profile) == profile }?.id
                ?: presets.firstOrNull { it.appliedTo(profile) == profile }?.id,
            modified = false
        )
    }
}

/** The presets of the EQ card: a menu of the built-in and own presets, and a button that saves the sound. */
@Composable
fun PresetPicker(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val activeId by viewModel.activePresetId.collectAsStateWithLifecycle()
    val presets = settings?.presets.orEmpty()
    val state = pickerState(activeId, presets, profile)
    val own = presets.firstOrNull { it.id == state.id }
    val builtIn = BuiltInPreset.entries.firstOrNull { it.id == state.id }
    val name = own?.name ?: builtIn?.let { stringResource(it.labelRes) } ?: stringResource(R.string.presets_none)

    var open by rememberSaveable { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }
    // Ids, not presets: they survive a rotation, and a preset deleted meanwhile closes its dialog.
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var loadingId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shareTitle = stringResource(R.string.preset_share)

    /** Loads [id] at once, or asks first when that would lose changes made since the last preset. */
    fun load(id: String) {
        open = false
        if (state.modified) {
            loadingId = id
        } else {
            loadPreset(viewModel, presets, id)
        }
    }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        // The name takes what the buttons leave and ends with an ellipsis; the buttons keep their size.
        Box(modifier = Modifier.weight(1f, fill = false)) {
            PickerButton(name = name, modified = state.modified, onClick = { open = true })
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.widthIn(min = 280.dp)
            ) {
                MenuSection(stringResource(R.string.presets_builtin))
                for (preset in BuiltInPreset.entries) {
                    PresetItem(name = stringResource(preset.labelRes), active = preset.id == state.id) {
                        load(preset.id)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                MenuSection(stringResource(R.string.presets_own))
                if (presets.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.presets_empty_title)) },
                        onClick = {},
                        enabled = false
                    )
                }
                for (preset in presets) {
                    PresetItem(
                        name = preset.name,
                        active = preset.id == state.id,
                        withEffects = preset.includesEffects,
                        actions = {
                            PresetActions(
                                onRename = {
                                    open = false
                                    renamingId = preset.id
                                },
                                onShare = {
                                    open = false
                                    scope.launch {
                                        val share = withContext(Dispatchers.IO) {
                                            sharePresetIntent(context, preset, shareTitle)
                                        }
                                        if (share == null || !context.startSafely(share)) {
                                            viewModel.logEvent("preset: could not be shared")
                                        }
                                    }
                                },
                                onDelete = {
                                    open = false
                                    deletingId = preset.id
                                }
                            )
                        }
                    ) {
                        load(preset.id)
                    }
                }
            }
        }
        Spacer(Modifier.size(8.dp))
        IconButton(
            onClick = { saving = true },
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.preset_save_title))
        }
    }

    if (saving) {
        SaveDialog(
            overwritable = own,
            // The type, never the device's own name: presets leave the phone in exports, backups and the sync.
            suggestedName = stringResource(
                R.string.preset_default_name,
                stringResource(output.type.labelRes),
                presets.size + 1
            ),
            onNew = { newName, effects ->
                viewModel.savePreset(newName, effects)
                saving = false
            },
            onOverwrite = { preset, effects ->
                viewModel.overwritePreset(preset.id, effects)
                saving = false
            },
            onDismiss = { saving = false }
        )
    }
    PresetDialogs(
        viewModel = viewModel,
        presets = presets,
        renamingId = renamingId,
        deletingId = deletingId,
        loadingId = loadingId,
        onRenamed = { renamingId = null },
        onDeleted = { deletingId = null },
        onLoaded = { loadingId = null }
    )
}

/**
 * The dialogs that rename, delete or load a preset, each open while its id is set; the callbacks
 * close them. A preset deleted meanwhile, for example by a sync, closes its dialog.
 */
@Composable
private fun PresetDialogs(
    viewModel: MainViewModel,
    presets: List<Preset>,
    renamingId: String?,
    deletingId: String?,
    loadingId: String?,
    onRenamed: () -> Unit,
    onDeleted: () -> Unit,
    onLoaded: () -> Unit
) {
    presets.firstOrNull { it.id == renamingId }?.let { preset ->
        NameDialog(
            title = stringResource(R.string.preset_rename),
            initial = preset.name,
            confirm = stringResource(R.string.preset_rename_confirm),
            onConfirm = {
                viewModel.renamePreset(preset.id, it)
                onRenamed()
            },
            onDismiss = { onRenamed() }
        )
    }
    presets.firstOrNull { it.id == deletingId }?.let { preset ->
        AlertDialog(
            onDismissRequest = { onDeleted() },
            title = { Text(stringResource(R.string.preset_delete_title, preset.name)) },
            text = { Text(stringResource(R.string.preset_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deletePreset(preset.id)
                    onDeleted()
                }) { Text(stringResource(R.string.preset_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { onDeleted() }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
    loadingId?.let { id ->
        val target = presets.firstOrNull { it.id == id }?.name
            ?: BuiltInPreset.entries.firstOrNull { it.id == id }?.let { stringResource(it.labelRes) }
        if (target == null) {
            // Deleted meanwhile, for example by a sync: there is nothing left to ask about.
            SideEffect(onLoaded)
        } else {
            // Like flattening: a stray tap must not lose what was changed since the last preset.
            AlertDialog(
                onDismissRequest = { onLoaded() },
                title = { Text(stringResource(R.string.preset_load_title, target)) },
                text = { Text(stringResource(R.string.preset_load_text)) },
                confirmButton = {
                    TextButton(onClick = {
                        onLoaded()
                        loadPreset(viewModel, presets, id)
                    }) { Text(stringResource(R.string.preset_load_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { onLoaded() }) { Text(stringResource(R.string.action_cancel)) }
                }
            )
        }
    }
}

/** Loads the built-in or own preset [id] onto the current output. */
private fun loadPreset(viewModel: MainViewModel, presets: List<Preset>, id: String) {
    BuiltInPreset.entries.firstOrNull { it.id == id }?.let(viewModel::loadBuiltIn)
        ?: presets.firstOrNull { it.id == id }?.let(viewModel::loadPreset)
}

/** The name of the preset in use; italic with a star once the sound has changed since. */
@Composable
private fun PickerButton(name: String, modified: Boolean, onClick: () -> Unit) {
    val changed = stringResource(R.string.presets_modified)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.height(40.dp).semantics { if (modified) stateDescription = changed }
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_bookmark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                if (modified) "$name *" else name,
                style = MaterialTheme.typography.titleSmall,
                fontStyle = if (modified) FontStyle.Italic else FontStyle.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = null)
        }
    }
}

@Composable
private fun MenuSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun PresetItem(
    name: String,
    active: Boolean,
    withEffects: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = { Text(name, color = if (active) colors.primary else colors.onSurface) },
        leadingIcon = {
            if (active) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    stringResource(R.string.preset_active),
                    tint = colors.primary
                )
            } else {
                Spacer(Modifier.size(24.dp))
            }
        },
        trailingIcon = if (withEffects || actions != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (withEffects) EffectsBadge()
                    actions?.invoke()
                }
            }
        } else {
            null
        },
        onClick = onClick,
        modifier = if (active) Modifier.background(colors.primary.copy(alpha = ACTIVE_ALPHA)) else Modifier
    )
}

@Composable
private fun EffectsBadge() {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.padding(end = 4.dp)
    ) {
        Text(
            stringResource(R.string.preset_with_effects),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** Rename, share and delete: only the user's own presets have them. */
@Composable
private fun PresetActions(onRename: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.preset_actions))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(12.dp)) {
            ActionItem(R.string.preset_rename, R.drawable.ic_edit) {
                open = false
                onRename()
            }
            ActionItem(R.string.preset_share, R.drawable.ic_share) {
                open = false
                onShare()
            }
            ActionItem(R.string.preset_delete, R.drawable.ic_delete) {
                open = false
                onDelete()
            }
        }
    }
}

@Composable
private fun ActionItem(label: Int, @DrawableRes icon: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        onClick = onClick
    )
}

/**
 * Saves the sound: as a new preset, or over [overwritable], the user's own preset in use.
 * Without one there is nothing to overwrite and only the name is asked for.
 */
@Composable
private fun SaveDialog(
    overwritable: Preset?,
    suggestedName: String,
    onNew: (String, Boolean) -> Unit,
    onOverwrite: (Preset, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var overwrite by rememberSaveable { mutableStateOf(overwritable != null) }
    var name by rememberSaveable { mutableStateOf(suggestedName) }
    var effects by rememberSaveable { mutableStateOf(overwritable?.includesEffects ?: true) }
    val nameField = @Composable {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(Preset.MAX_NAME_LENGTH) },
            label = { Text(stringResource(R.string.preset_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preset_save_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.preset_save_text), style = MaterialTheme.typography.bodyMedium)
                if (overwritable == null) {
                    nameField()
                } else {
                    Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SaveOption(
                            title = stringResource(R.string.preset_overwrite, overwritable.name),
                            text = stringResource(R.string.preset_overwrite_text),
                            selected = overwrite,
                            onSelect = { overwrite = true }
                        )
                        SaveOption(
                            title = stringResource(R.string.preset_save_new),
                            text = stringResource(R.string.preset_save_new_text),
                            selected = !overwrite,
                            onSelect = { overwrite = false }
                        ) { if (!overwrite) nameField() }
                    }
                }
                SwitchRow(
                    title = stringResource(R.string.preset_include_effects),
                    subtitle = stringResource(R.string.preset_include_effects_text),
                    checked = effects,
                    onCheckedChange = { effects = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (overwrite && overwritable != null) onOverwrite(overwritable, effects) else onNew(name, effects)
                },
                enabled = overwrite || name.isNotBlank()
            ) { Text(stringResource(R.string.preset_save_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        modifier = Modifier.widthIn(max = 560.dp)
    )
}

@Composable
private fun SaveOption(
    title: String,
    text: String,
    selected: Boolean,
    onSelect: () -> Unit,
    content: @Composable () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primary.copy(alpha = ACTIVE_ALPHA) else colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selected, onClick = null)
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            content()
        }
    }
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
                onValueChange = { name = it.take(Preset.MAX_NAME_LENGTH) },
                label = { Text(stringResource(R.string.preset_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

/** The tint of the preset in use and of the chosen way to save. */
private const val ACTIVE_ALPHA = 0.1f
