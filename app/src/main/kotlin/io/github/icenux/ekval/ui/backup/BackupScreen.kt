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
import androidx.compose.runtime.remember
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
    var message by remember { mutableStateOf<BackupMessage?>(null) }
    var pending by remember { mutableStateOf<BackupFile?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri !=
            null
        ) {
            viewModel.exportBackup(uri) { ok ->
                message =
                    if (ok) BackupMessage.EXPORTED else BackupMessage.EXPORT_FAILED
            }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.readBackup(uri) { read ->
                when (read) {
                    is BackupRead.Ready -> pending = read.backup
                    BackupRead.Newer -> message = BackupMessage.NEWER
                    BackupRead.Invalid -> message = BackupMessage.INVALID
                }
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
                        export.launch(BackupJson.fileName(LocalDate.now().toString()))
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

    pending?.let { backup ->
        val profiles = pluralStringResource(R.plurals.backup_profiles, backup.profiles.size, backup.profiles.size)
        val presets = pluralStringResource(R.plurals.backup_presets, backup.presets.size, backup.presets.size)
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = { Text(stringResource(R.string.backup_restore_confirm_text, profiles, presets)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.restoreBackup(backup)
                    pending = null
                    message = BackupMessage.RESTORED
                }) { Text(stringResource(R.string.backup_restore_action)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}
