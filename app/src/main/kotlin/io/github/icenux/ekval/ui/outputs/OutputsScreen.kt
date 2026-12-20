package io.github.icenux.ekval.ui.outputs

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.CardShape
import io.github.icenux.ekval.ui.eq.iconRes

/**
 * The Outputs tab: one profile per output type and one per remembered Bluetooth or USB device.
 * The EQ and Effects tabs always edit the profile of the output that plays now; here the profiles
 * can be compared, copied, reset and forgotten.
 */
@Composable
fun OutputsScreen(viewModel: MainViewModel, onOpenEq: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val active by viewModel.output.collectAsStateWithLifecycle()
    val current = settings ?: return
    var resetting by rememberSaveable { mutableStateOf<OutputType?>(null) }
    var forgetting by rememberSaveable { mutableStateOf<String?>(null) }
    val activeKey = active.key?.takeIf { it in current.devices }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.tab_outputs), style = MaterialTheme.typography.headlineLarge)
            Text(
                stringResource(R.string.outputs_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        for (type in OutputType.entries) {
            OutputCard(
                icon = type.iconRes,
                title = stringResource(type.labelRes),
                summary = profileSummary(current.profiles[type], forNewDevices = type.hasDevices),
                active = type == active.type && activeKey == null,
                onOpenEq = onOpenEq
            ) {
                CopyButton(OutputType.entries.filter { it != type && current.profiles[it] != null }) { source ->
                    viewModel.updateSettings { it.copyProfile(from = source, to = type) }
                }
                OutlinedButton(onClick = { resetting = type }, enabled = current.profiles[type] != null) {
                    Text(stringResource(R.string.outputs_reset))
                }
            }
            for ((key, device) in current.devices.filterValues { it.type == type }.toSortedMap()) {
                OutputCard(
                    icon = type.iconRes,
                    title = device.name,
                    summary = profileSummary(device.profile, forNewDevices = false),
                    active = key == activeKey,
                    onOpenEq = onOpenEq,
                    modifier = Modifier.padding(start = 32.dp)
                ) {
                    OutlinedButton(onClick = { forgetting = key }) { Text(stringResource(R.string.outputs_forget)) }
                }
            }
            for ((key, device) in current.waitingDevices.filterValues { it.type == type }.toSortedMap()) {
                OutputCard(
                    icon = type.iconRes,
                    title = device.name,
                    summary = stringResource(
                        R.string.outputs_waiting,
                        profileSummary(device.profile, forNewDevices = false)
                    ),
                    active = false,
                    onOpenEq = onOpenEq,
                    modifier = Modifier.padding(start = 32.dp)
                ) {
                    OutlinedButton(onClick = { forgetting = key }) { Text(stringResource(R.string.outputs_forget)) }
                }
            }
        }
    }

    forgetting?.let { key ->
        val name = (current.devices[key] ?: current.waitingDevices[key])?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.outputs_forget_title, name)) },
            text = { Text(stringResource(R.string.outputs_forget_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateSettings { it.withoutDevice(key) }
                    forgetting = null
                }) { Text(stringResource(R.string.outputs_forget)) }
            },
            dismissButton = {
                TextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    resetting?.let { type ->
        AlertDialog(
            onDismissRequest = { resetting = null },
            title = { Text(stringResource(R.string.outputs_reset_title, stringResource(type.labelRes))) },
            text = { Text(stringResource(R.string.outputs_reset_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateSettings { it.resetProfile(type) }
                    resetting = null
                }) { Text(stringResource(R.string.outputs_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { resetting = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun OutputCard(
    @DrawableRes icon: Int,
    title: String,
    summary: String,
    active: Boolean,
    onOpenEq: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = if (active) colors.primaryContainer else colors.surfaceContainer,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurface
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(summary, style = MaterialTheme.typography.bodyMedium)
                }
                if (active) {
                    Text(
                        stringResource(R.string.outputs_playing_now),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (active) {
                    FilledTonalButton(onClick = onOpenEq) { Text(stringResource(R.string.outputs_edit)) }
                }
                actions()
            }
        }
    }
}

/** Bluetooth and USB devices are remembered one by one; their type's profile is where new ones start. */
private val OutputType.hasDevices: Boolean get() = this == OutputType.BLUETOOTH || this == OutputType.USB

@Composable
private fun CopyButton(sources: List<OutputType>, onCopyFrom: (OutputType) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, enabled = sources.isNotEmpty()) {
            Text(stringResource(R.string.outputs_copy_from))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (source in sources) {
                DropdownMenuItem(
                    text = { Text(stringResource(source.labelRes)) },
                    leadingIcon = { Icon(painterResource(source.iconRes), contentDescription = null) },
                    onClick = {
                        open = false
                        onCopyFrom(source)
                    }
                )
            }
        }
    }
}

@Composable
private fun profileSummary(profile: Profile?, forNewDevices: Boolean): String {
    val text = if (profile == null) {
        stringResource(R.string.outputs_not_set)
    } else {
        val eq = profile.postEq
        val flat = Channel.entries.all { channel -> eq.gainsFor(channel).all { it == 0.0 } }
        if (flat) {
            stringResource(R.string.outputs_flat)
        } else {
            pluralStringResource(R.plurals.outputs_bands, eq.bands.count, eq.bands.count)
        }
    }
    return if (forNewDevices) stringResource(R.string.outputs_for_new_devices, text) else text
}

/** Replaces the profile of [to] with a copy of [from]; nothing happens when [from] was never set up. */
fun Settings.copyProfile(from: OutputType, to: OutputType): Settings {
    val source = profiles[from] ?: return this
    return withProfile(to, source)
}

/** Makes [type] play without effect again, as if it was never set up. */
fun Settings.resetProfile(type: OutputType): Settings = copy(profiles = profiles - type)
