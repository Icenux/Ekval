package io.github.icenux.ekval.ui.eq

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.engine.BackendState
import io.github.icenux.ekval.data.model.Attenuator
import io.github.icenux.ekval.data.model.BandSet
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.CardShape
import io.github.icenux.ekval.ui.components.InfoCard
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

@Composable
fun EqScreen(viewModel: MainViewModel, onOpenAttenuator: () -> Unit, onOpenPresets: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val backend by viewModel.backend.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val config by viewModel.engineConfig.collectAsStateWithLifecycle()
    val current = settings ?: Settings()

    var channel by rememberSaveable { mutableStateOf(Channel.LEFT) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var exact by rememberSaveable { mutableStateOf<Int?>(null) }

    val postEq = profile.postEq
    val activeChannel = if (postEq.linked) Channel.LEFT else channel
    val gains = postEq.gainsFor(activeChannel)
    val selectedIndex = selected.coerceIn(0, gains.lastIndex)
    val locale = LocalConfiguration.current.locales[0]

    fun setGain(index: Int, gainDb: Double) {
        viewModel.editProfile { it.copy(postEq = it.postEq.withBandGain(activeChannel, index, gainDb)) }
        selected = index
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MainSwitchHeader(viewModel, current, output, backend, onOpenPresets)
        if (current.enabled && backend.hasFailure) {
            InfoCard(
                title = stringResource(R.string.eq_not_attached_title),
                text = stringResource(R.string.eq_not_attached_text),
                icon = R.drawable.ic_error,
                error = true
            )
        }
        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
                EqHeader(
                    bands = postEq.bands,
                    linked = postEq.linked,
                    channel = activeChannel,
                    canFlatten = !postEq.flattened().equals(postEq),
                    onBands = { set ->
                        // Keep the selection on the band nearest to the one selected before.
                        val previous = postEq.bands.frequencies[selectedIndex]
                        selected = set.frequencies.indices.minBy { abs(ln(set.frequencies[it] / previous)) }
                        viewModel.editProfile { it.copy(postEq = it.postEq.copy(bands = set)) }
                    },
                    onLinked = { linked ->
                        viewModel.editProfile {
                            it.copy(postEq = if (linked) it.postEq.relinked() else it.postEq.unlinked())
                        }
                        channel = Channel.LEFT
                    },
                    onChannel = { channel = it },
                    onFlatten = { viewModel.editProfile { it.copy(postEq = it.postEq.flattened()) } }
                )
                Row(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
                    Preamp(
                        automatic = profile.attenuator.automatic,
                        valueDb = config.attenuationDb,
                        locale = locale,
                        onValue = { db ->
                            viewModel.editProfile {
                                it.copy(
                                    attenuator = Attenuator(
                                        automatic = false,
                                        manualDb =
                                            (db * TENTHS).roundToLong() / TENTHS
                                    )
                                )
                            }
                        },
                        onAutomatic = { on ->
                            viewModel.editProfile {
                                it.copy(attenuator = Attenuator(automatic = on, manualDb = config.attenuationDb))
                            }
                        },
                        onOpen = onOpenAttenuator,
                        modifier = Modifier.width(124.dp).fillMaxHeight()
                    )
                    VerticalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    GainScale(modifier = Modifier.width(44.dp).fillMaxHeight().padding(end = 4.dp))
                    BandSurface(
                        bands = postEq.bands,
                        gains = gains,
                        selected = selectedIndex,
                        locale = locale,
                        onSelect = { selected = it },
                        onGain = ::setGain,
                        onExact = {
                            selected = it
                            exact = it
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
    exact?.let { index ->
        ExactGainDialog(
            band = bandName(postEq.bands.frequencies[index], locale),
            gainDb = gains[index],
            locale = locale,
            onSet = {
                setGain(index, it)
                exact = null
            },
            onDismiss = { exact = null }
        )
    }
}

@Composable
private fun EqHeader(
    bands: BandSet,
    linked: Boolean,
    channel: Channel,
    canFlatten: Boolean,
    onBands: (BandSet) -> Unit,
    onLinked: (Boolean) -> Unit,
    onChannel: (Channel) -> Unit,
    onFlatten: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.eq_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        if (!linked) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.width(160.dp)) {
                Channel.entries.forEachIndexed { i, entry ->
                    SegmentedButton(
                        selected = channel == entry,
                        onClick = { onChannel(entry) },
                        shape = SegmentedButtonDefaults.itemShape(i, Channel.entries.size),
                        icon = {}
                    ) {
                        Text(
                            stringResource(
                                if (entry ==
                                    Channel.LEFT
                                ) {
                                    R.string.eq_channel_left_short
                                } else {
                                    R.string.eq_channel_right_short
                                }
                            )
                        )
                    }
                }
            }
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.width(280.dp)) {
            BandSet.entries.forEachIndexed { index, set ->
                SegmentedButton(
                    selected = set == bands,
                    onClick = { onBands(set) },
                    shape = SegmentedButtonDefaults.itemShape(index, BandSet.entries.size),
                    icon = {}
                ) { Text(set.count.toString()) }
            }
        }
        FilledTonalIconToggleButton(checked = !linked, onCheckedChange = { onLinked(!it) }) {
            Icon(
                painterResource(if (linked) R.drawable.ic_link else R.drawable.ic_link_off),
                contentDescription = stringResource(
                    if (linked) R.string.eq_split_channels else R.string.eq_link_channels
                )
            )
        }
        IconButton(onClick = onFlatten, enabled = canFlatten) {
            Icon(painterResource(R.drawable.ic_restart_alt), stringResource(R.string.eq_bands_flatten))
        }
    }
}

/** The preamp: one slider that lowers the sound before the EQ, set automatically unless moved. */
@Composable
private fun Preamp(
    automatic: Boolean,
    valueDb: Double,
    locale: Locale,
    onValue: (Double) -> Unit,
    onAutomatic: (Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(R.string.attenuator_title)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            formatGain(valueDb, locale),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        SingleSlider(
            value = valueDb,
            range = PREAMP_MIN_DB..0.0,
            onValue = onValue,
            modifier = Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = label }
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpen).padding(vertical = 6.dp)
        )
        FilterChip(
            selected = automatic,
            onClick = { onAutomatic(!automatic) },
            label = { Text(stringResource(R.string.attenuator_mode_auto), maxLines = 1) }
        )
    }
}

/** Types a band's gain exactly; accepts a comma or a point and a typographic minus. */
@Composable
private fun ExactGainDialog(
    band: String,
    gainDb: Double,
    locale: Locale,
    onSet: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(formatGain(gainDb, locale).removePrefix("+")) }
    val value = parseGain(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(band) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                suffix = { Text("dB") },
                singleLine = true,
                isError = value == null,
                supportingText = { Text(stringResource(R.string.eq_exact_range)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onSet) }, enabled = value != null) {
                Text(stringResource(R.string.eq_exact_set))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

/** The typed gain, or null when it is not a number within the EQ's range. */
internal fun parseGain(text: String): Double? {
    val value = text.trim().replace('\u2212', '-').replace(',', '.').toDoubleOrNull() ?: return null
    return if (value in -EqLimits.MAX_GAIN_DB..EqLimits.MAX_GAIN_DB) EqLimits.roundGain(value) else null
}

private const val TENTHS = 10.0
private const val PREAMP_MIN_DB = -24.0

@Composable
private fun MainSwitchHeader(
    viewModel: MainViewModel,
    settings: Settings,
    output: OutputType,
    backend: BackendState,
    onOpenPresets: () -> Unit
) {
    val context = LocalContext.current
    var explain by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // The effect works without the permission; only the notification stays hidden.
        viewModel.setEnabled(true)
    }
    val onToggle: (Boolean) -> Unit = { on ->
        when {
            !on -> viewModel.setEnabled(false)
            context.hasNotificationPermission() || settings.notificationsAsked -> viewModel.setEnabled(true)
            else -> explain = true
        }
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(output.labelRes), style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(output.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    engineStatus(settings.enabled, backend),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onOpenPresets) {
            Icon(painterResource(R.drawable.ic_bookmark), stringResource(R.string.presets_title))
        }
        Spacer(Modifier.width(8.dp))
        val switchLabel = stringResource(R.string.main_switch)
        Switch(
            checked = settings.enabled,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = switchLabel }
        )
    }
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            icon = { Icon(painterResource(R.drawable.ic_notifications), contentDescription = null) },
            title = { Text(stringResource(R.string.notifications_title)) },
            text = { Text(stringResource(R.string.notifications_text)) },
            confirmButton = {
                TextButton(onClick = {
                    explain = false
                    viewModel.updateSettings { it.copy(notificationsAsked = true) }
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text(stringResource(R.string.action_continue)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    explain = false
                    viewModel.updateSettings { it.copy(notificationsAsked = true) }
                    viewModel.setEnabled(true)
                }) { Text(stringResource(R.string.action_not_now)) }
            }
        )
    }
}

private fun Context.hasNotificationPermission(): Boolean =
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

val OutputType.iconRes: Int
    get() = when (this) {
        OutputType.SPEAKER -> R.drawable.ic_speaker
        OutputType.WIRED -> R.drawable.ic_headphones
        OutputType.USB -> R.drawable.ic_usb
        OutputType.BLUETOOTH -> R.drawable.ic_bluetooth
    }

@Composable
fun engineStatus(enabled: Boolean, backend: BackendState): String = when {
    !enabled -> stringResource(R.string.engine_off)
    backend.hasFailure -> stringResource(R.string.engine_failed_short)
    backend.attachedCount == 0 -> stringResource(R.string.engine_waiting)
    else -> pluralStringResource(R.plurals.engine_sessions, backend.attachedCount, backend.attachedCount)
}
