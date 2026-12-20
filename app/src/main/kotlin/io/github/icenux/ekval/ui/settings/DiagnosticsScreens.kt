package io.github.icenux.ekval.ui.settings

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.engine.BuiltInKind
import io.github.icenux.ekval.data.model.AttachMode
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.meter.canMeterLevels
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.EmptyState
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading
import io.github.icenux.ekval.ui.components.SubPage

/** A page of settings: a scrolling column under the top bar. */
@Composable
internal fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    SubPage(title = title, onBack = onBack) { modifier ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { content() }
    }
}

/** One fact on a line: a name and whether it holds. */
@Composable
private fun StatusRow(title: String, ok: Boolean, detail: String? = null, optional: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Red only where something is missing that the effect needs; an optional item is neutral.
        Icon(
            painterResource(
                when {
                    ok -> R.drawable.ic_check
                    optional -> R.drawable.ic_info
                    else -> R.drawable.ic_error
                }
            ),
            contentDescription = stringResource(if (ok) R.string.status_yes else R.string.status_no),
            tint = when {
                ok -> colors.primary
                optional -> colors.onSurfaceVariant
                else -> colors.error
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun builtInName(kind: BuiltInKind): Int = when (kind) {
    BuiltInKind.BASS_BOOST -> R.string.bass_boost_title
    BuiltInKind.LOUDNESS -> R.string.loudness_title
    BuiltInKind.VIRTUALIZER -> R.string.virtualizer_title
    BuiltInKind.REVERB -> R.string.reverb_title
}

@Composable
fun CompatibilityScreen(viewModel: MainViewModel, onBack: () -> Unit, onOpenLog: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val backend by viewModel.backend.collectAsStateWithLifecycle()
    val current = settings ?: Settings()
    SettingsPage(stringResource(R.string.compat_title), onBack) {
        if (!viewModel.engineSupported) {
            InfoCard(
                title = stringResource(R.string.compat_no_engine_title),
                text = stringResource(R.string.compat_no_engine_text),
                icon = R.drawable.ic_error,
                error = true
            )
        } else if (backend.hasFailure) {
            InfoCard(
                title = stringResource(R.string.eq_not_attached_title),
                text = backend.lastError ?: stringResource(R.string.eq_not_attached_text),
                icon = R.drawable.ic_error,
                error = true
            )
        }
        SectionHeading(stringResource(R.string.compat_effects))
        SectionCard {
            StatusRow(
                stringResource(R.string.compat_engine),
                viewModel.engineSupported,
                stringResource(R.string.compat_engine_detail)
            )
            BuiltInKind.entries.forEach { kind ->
                StatusRow(stringResource(builtInName(kind)), kind in viewModel.builtInSupport)
            }
        }
        SectionHeading(stringResource(R.string.compat_attach))
        SectionCard {
            Column(modifier = Modifier.selectableGroup()) {
                AttachMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = mode == current.attachMode,
                                role = Role.RadioButton,
                                onClick = { viewModel.updateSettings { it.copy(attachMode = mode) } }
                            )
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(mode.labelRes), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(mode.detailRes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RadioButton(selected = mode == current.attachMode, onClick = null)
                    }
                }
            }
            StatusRow(
                stringResource(R.string.compat_attached, backend.attachedCount),
                !backend.hasFailure,
                backend.lastError
            )
        }
        SectionHeading(stringResource(R.string.compat_limits))
        SectionCard {
            listOf(
                R.string.compat_limit_sessions,
                R.string.compat_limit_vendor,
                R.string.compat_limit_builtin
            ).forEach {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }
        SectionCard {
            LinkRow(
                title = stringResource(R.string.log_title),
                subtitle = stringResource(R.string.log_subtitle),
                icon = R.drawable.ic_info,
                onClick = onOpenLog
            )
        }
    }
}

private val AttachMode.labelRes: Int
    get() = when (this) {
        AttachMode.SESSIONS -> R.string.attach_sessions
        AttachMode.GLOBAL -> R.string.attach_global
    }

private val AttachMode.detailRes: Int
    get() = when (this) {
        AttachMode.SESSIONS -> R.string.attach_sessions_detail
        AttachMode.GLOBAL -> R.string.attach_global_detail
    }

private fun Context.notificationsAllowed(): Boolean =
    getSystemService(NotificationManager::class.java).areNotificationsEnabled()

/** The system page of the app, where its permissions are granted and taken back. */
internal fun Context.openAppSettings() {
    startSafely(
        Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", packageName, null))
    )
}

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var notifications by remember { mutableStateOf(context.notificationsAllowed()) }
    var unrestricted by remember { mutableStateOf(context.isUnrestricted()) }
    var microphone by remember { mutableStateOf(context.canMeterLevels()) }
    // All are granted on system pages; look again whenever this page comes back.
    LifecycleResumeEffect(Unit) {
        notifications = context.notificationsAllowed()
        unrestricted = context.isUnrestricted()
        microphone = context.canMeterLevels()
        onPauseOrDispose {}
    }
    SettingsPage(stringResource(R.string.permissions_title), onBack) {
        SectionCard {
            StatusRow(
                stringResource(R.string.permissions_notifications),
                notifications,
                stringResource(R.string.permissions_notifications_detail),
                optional = true
            )
            TextButton(
                onClick = {
                    context.startSafely(
                        Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                },
                modifier = Modifier.padding(start = 56.dp)
            ) { Text(stringResource(R.string.permissions_open)) }
            StatusRow(
                stringResource(R.string.service_battery),
                unrestricted,
                stringResource(R.string.permissions_battery_detail),
                optional = true
            )
            TextButton(
                onClick = { context.openBatterySettings(unrestricted) },
                modifier = Modifier.padding(start = 56.dp)
            ) { Text(stringResource(R.string.permissions_open)) }
            StatusRow(
                stringResource(R.string.permissions_microphone),
                microphone,
                stringResource(R.string.permissions_microphone_detail),
                optional = true
            )
            TextButton(
                onClick = { context.openAppSettings() },
                modifier = Modifier.padding(start = 56.dp)
            ) { Text(stringResource(R.string.permissions_open)) }
        }
        InfoCard(
            title = stringResource(R.string.permissions_nothing_else_title),
            text = stringResource(R.string.permissions_nothing_else_text),
            icon = R.drawable.ic_check
        )
    }
}

@Composable
fun LogScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val lines by viewModel.logLines.collectAsStateWithLifecycle()
    var exported by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) viewModel.exportLog(uri) { exported = it }
    }
    SettingsPage(stringResource(R.string.log_title), onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { export.launch("ekval-log.txt") }, enabled = lines.isNotEmpty()) {
                Icon(painterResource(R.drawable.ic_share), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.log_export))
            }
            OutlinedButton(onClick = { viewModel.clearLog() }, enabled = lines.isNotEmpty()) {
                Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.log_clear))
            }
        }
        exported?.let { ok ->
            Text(
                stringResource(if (ok) R.string.log_exported else R.string.log_export_failed),
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        Text(
            stringResource(R.string.log_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (lines.isEmpty()) {
            EmptyState(
                R.drawable.ic_info,
                stringResource(R.string.log_empty_title),
                stringResource(R.string.log_empty_text)
            )
        } else {
            SectionCard {
                SelectionContainer {
                    Text(
                        lines.asReversed().joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
