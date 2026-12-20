package io.github.icenux.ekval.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.store.BackupFile
import io.github.icenux.ekval.data.store.BackupJson
import io.github.icenux.ekval.data.store.BackupParts
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading
import io.github.icenux.ekval.ui.components.SubPage
import io.github.icenux.ekval.ui.components.SwitchRow
import java.time.LocalDate

/** A message after exporting or restoring. */
private enum class BackupMessage(val title: Int, val text: Int, val error: Boolean) {
    EXPORTED(R.string.backup_exported, R.string.backup_exported_text, false),
    EXPORT_FAILED(R.string.backup_export_failed, R.string.backup_export_failed_text, true),
    RESTORED(R.string.backup_restored, R.string.backup_restored_text, false),
    NEWER(R.string.backup_restore_failed, R.string.preset_import_newer, true),
    INVALID(R.string.backup_restore_failed, R.string.backup_import_invalid, true)
}

/** Backup of the sound to a file, and Android's own backup. */
@Composable
fun BackupScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: Settings()
    var message by rememberSaveable { mutableStateOf<BackupMessage?>(null) }
    val pending by viewModel.pendingBackup.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(false) }
    var withOutputs by rememberSaveable { mutableStateOf(true) }
    var withDevices by rememberSaveable { mutableStateOf(false) }
    var withPresets by rememberSaveable { mutableStateOf(true) }
    val deviceCount = current.namedDevices().size
    val parts = BackupParts(outputs = withOutputs, devices = withDevices && deviceCount > 0, presets = withPresets)
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri, parts) { ok ->
                message = if (ok) BackupMessage.EXPORTED else BackupMessage.EXPORT_FAILED
            }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.readBackup(uri) { read ->
                message = if (read == BackupRead.Newer) BackupMessage.NEWER else BackupMessage.INVALID
            }
        }
    }

    SubPage(title = stringResource(R.string.backup_title), onBack = onBack) { modifier ->
        Column(
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            message?.let {
                InfoCard(
                    title = stringResource(it.title),
                    text = stringResource(it.text),
                    icon = if (it.error) R.drawable.ic_error else R.drawable.ic_check,
                    error = it.error
                )
            }
            SectionHeading(stringResource(R.string.backup_file))
            SectionCard {
                LinkRow(
                    title = stringResource(R.string.backup_export),
                    subtitle = stringResource(R.string.backup_export_subtitle),
                    icon = R.drawable.ic_download,
                    onClick = {
                        message = null
                        choosing = true
                    }
                )
                LinkRow(
                    title = stringResource(R.string.backup_restore),
                    subtitle = stringResource(R.string.backup_restore_subtitle),
                    icon = R.drawable.ic_upload,
                    onClick = {
                        message = null
                        restore.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                    }
                )
            }
            SyncSection(viewModel)
            SectionHeading(stringResource(R.string.backup_android))
            SectionCard {
                SwitchRow(
                    title = stringResource(R.string.backup_android_switch),
                    subtitle = stringResource(R.string.backup_android_subtitle),
                    checked = current.autoBackup,
                    onCheckedChange = { on -> viewModel.updateSettings { it.copy(autoBackup = on) } },
                    icon = R.drawable.ic_cloud
                )
            }
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.backup_parts_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SwitchRow(
                        title = stringResource(R.string.backup_parts_outputs),
                        subtitle = stringResource(R.string.backup_parts_outputs_text),
                        checked = withOutputs,
                        onCheckedChange = { withOutputs = it }
                    )
                    if (deviceCount > 0) {
                        SwitchRow(
                            title = stringResource(R.string.backup_parts_devices),
                            subtitle = pluralStringResource(
                                R.plurals.backup_parts_devices_text,
                                deviceCount,
                                deviceCount
                            ),
                            checked = withDevices,
                            onCheckedChange = { withDevices = it }
                        )
                    }
                    SwitchRow(
                        title = stringResource(R.string.backup_parts_presets),
                        subtitle = pluralStringResource(
                            R.plurals.backup_presets,
                            current.presets.size,
                            current.presets.size
                        ),
                        checked = withPresets,
                        onCheckedChange = { withPresets = it }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        choosing = false
                        export.launch(BackupJson.fileName(LocalDate.now().toString()))
                    },
                    enabled = parts.any
                ) { Text(stringResource(R.string.action_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    pending?.let { backup ->
        AlertDialog(
            onDismissRequest = viewModel::dismissBackup,
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = { Text(restoreSummary(backup)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restoreBackup(backup)
                    message = BackupMessage.RESTORED
                }) { Text(stringResource(R.string.backup_restore_action)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissBackup) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

/** What [backup] holds, one part a line, and what restoring it does. */
@Composable
private fun restoreSummary(backup: BackupFile): String {
    val parts = listOfNotNull(
        backup.profiles?.let { pluralStringResource(R.plurals.backup_contains_outputs, it.size, it.size) },
        backup.devices?.let { pluralStringResource(R.plurals.backup_contains_devices, it.size, it.size) },
        backup.presets?.let { pluralStringResource(R.plurals.backup_presets, it.size, it.size) }
    ).map { stringResource(R.string.backup_contains_item, it) }
    val text = stringResource(R.string.backup_restore_confirm_text, parts.joinToString("\n"))
    return if (backup.devices.isNullOrEmpty()) text else text + "\n\n" + stringResource(R.string.backup_restore_devices)
}
