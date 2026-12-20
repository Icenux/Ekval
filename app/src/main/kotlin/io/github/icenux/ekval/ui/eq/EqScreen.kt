package io.github.icenux.ekval.ui.eq

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.Listening
import io.github.icenux.ekval.audio.dsp.Response
import io.github.icenux.ekval.audio.dsp.effectsCurve
import io.github.icenux.ekval.audio.engine.BackendState
import io.github.icenux.ekval.data.model.Attenuator
import io.github.icenux.ekval.data.model.BandSet
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.OutputDevice
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.meter.BandLevels
import io.github.icenux.ekval.meter.rememberBandLevels
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.CardShape
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.presets.PresetPicker
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

@Composable
fun EqScreen(viewModel: MainViewModel, onOpenAttenuator: () -> Unit, onOpenCompatibility: () -> Unit = {}) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val backend by viewModel.backend.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val config by viewModel.engineConfig.collectAsStateWithLifecycle()
    val current = settings ?: Settings()

    // The band last touched, and the band whose value is being typed; -1 when none.
    var selectedChannel by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var exactChannel by rememberSaveable { mutableIntStateOf(-1) }
    var exact by rememberSaveable { mutableIntStateOf(-1) }

    val postEq = profile.postEq
    val volume by viewModel.volumePercent.collectAsStateWithLifecycle()
    val effects = effectsCurve(profile, Listening(volume))
    val channels = if (postEq.linked) listOf(Channel.LEFT) else Channel.entries
    val selectedIndex = selected.coerceIn(0, postEq.bands.count - 1)
    val locale = LocalConfiguration.current.locales[0]
    // The device has no Visualizer for the output mix, or refuses it: the meter cannot show anything.
    var meterUnavailable by rememberSaveable { mutableStateOf(false) }
    val levels = rememberBandLevels(
        enabled = current.enabled && current.levelMeter,
        frequencies = postEq.bands.frequencies,
        onFailure = { reason ->
            viewModel.logEvent(reason)
            meterUnavailable = true
        }
    )

    fun setGain(channel: Channel, index: Int, gainDb: Double) {
        viewModel.editProfile { it.copy(postEq = it.postEq.withBandGain(channel, index, gainDb)) }
        selectedChannel = channel.ordinal
        selected = index
    }

    val metrics = pageMetrics()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = metrics.pageMargin, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MainSwitchHeader(viewModel, current, output, backend)
        AnimatedVisibility(
            visible = current.enabled,
            modifier = Modifier.weight(1f),
            enter = fadeIn(tween(SWITCH_MS)) + slideInVertically(tween(SWITCH_MS)) { it / SLIDE_PART },
            exit = fadeOut(tween(SWITCH_MS)) + slideOutVertically(tween(SWITCH_MS)) { it / SLIDE_PART }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (backend.hasFailure) {
                    InfoCard(
                        title = stringResource(R.string.eq_not_attached_title),
                        text = stringResource(R.string.eq_not_attached_text),
                        icon = R.drawable.ic_error,
                        error = true,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenCompatibility)
                    )
                }
                if (current.levelMeter && meterUnavailable) {
                    InfoCard(
                        title = stringResource(R.string.meter_unavailable_title),
                        text = stringResource(R.string.meter_unavailable_text),
                        icon = R.drawable.ic_graphic_eq
                    )
                }
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(
                            start = metrics.cardStart,
                            end = metrics.cardEnd,
                            top = 8.dp,
                            bottom = 12.dp
                        )
                    ) {
                        EqHeader(
                            viewModel = viewModel,
                            bands = postEq.bands,
                            linked = postEq.linked,
                            canFlatten = postEq.flattened() != postEq,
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
                                selectedChannel = 0
                            },
                            onFlatten = { viewModel.editProfile { it.copy(postEq = it.postEq.flattened()) } }
                        )
                        Column(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
                            for (channel in channels) {
                                ChannelRow(
                                    postEq = postEq,
                                    channel = channel,
                                    effects = effects,
                                    selected = if (channel.ordinal == selectedChannel) selectedIndex else -1,
                                    locale = locale,
                                    metrics = metrics,
                                    meter = if (channel == channels.first()) levels else null,
                                    onSelect = {
                                        selectedChannel = channel.ordinal
                                        selected = it
                                    },
                                    onGain = { index, db -> setGain(channel, index, db) },
                                    onExact = {
                                        selectedChannel = channel.ordinal
                                        selected = it
                                        exactChannel = channel.ordinal
                                        exact = it
                                    },
                                    modifier = Modifier.fillMaxWidth().weight(1f)
                                )
                            }
                        }
                        Preamp(
                            attenuator = profile.attenuator,
                            valueDb = config.attenuationDb,
                            locale = locale,
                            onValue = { db ->
                                viewModel.editProfile {
                                    it.copy(attenuator = it.attenuator.copy(automatic = false, manualDb = db))
                                }
                            },
                            onEnabled = { on ->
                                viewModel.editProfile { it.copy(attenuator = it.attenuator.copy(enabled = on)) }
                            },
                            onOpen = onOpenAttenuator,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
    if (exact >= 0 && exactChannel >= 0) {
        val channel = Channel.entries[exactChannel]
        val index = exact.coerceIn(0, postEq.bands.count - 1)
        ExactGainDialog(
            band = bandName(postEq.bands.frequencies[index], locale),
            gainDb = postEq.gainsFor(channel)[index],
            locale = locale,
            onSet = {
                setGain(channel, index, it)
                exact = -1
            },
            onDismiss = { exact = -1 }
        )
    }
}

/** The page is as wide as the window; a phone takes narrower margins so that the bands fit. */
@Composable
private fun pageMetrics(): EqMetrics =
    EqMetrics.of(with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() })

/**
 * The room the meter takes above the bands: its row once it reads, nothing until then. Only the
 * meter itself reads the levels, so new ones redraw its row and nothing else.
 */
@Composable
private fun meterRoom(levels: State<BandLevels?>): Dp {
    val metered by remember(levels) { derivedStateOf { levels.value != null } }
    return if (metered) METER_ROW else 0.dp
}

/**
 * The scale and the surface of one channel. [meter] is given to the first one only: the meter
 * hears the mix, so one stands for both channels.
 */
@Composable
private fun ChannelRow(
    postEq: PostEq,
    channel: Channel,
    effects: Response,
    selected: Int,
    locale: Locale,
    metrics: EqMetrics,
    meter: State<BandLevels?>?,
    onSelect: (Int) -> Unit,
    onGain: (Int, Double) -> Unit,
    onExact: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val top = meter?.let { meterRoom(it) } ?: 0.dp
    val gains = postEq.gainsFor(channel)
    Row(modifier = modifier) {
        GainScale(
            title = if (postEq.linked) null else stringResource(channel.shortLabel),
            top = top,
            whole = metrics.wholeDb,
            modifier = Modifier
                .width(metrics.scaleWidth)
                .fillMaxHeight()
                .padding(start = metrics.scaleStart, end = metrics.scaleEnd)
        )
        BandSurface(
            bands = postEq.bands,
            gains = gains,
            withEffects = postEq.bands.frequencies.mapIndexed { i, hz -> gains[i] + effects.gainDb(hz) },
            selected = selected,
            locale = locale,
            onSelect = onSelect,
            onGain = onGain,
            onExact = onExact,
            minColumn = metrics.minColumn(postEq.bands.count),
            modifier = Modifier.weight(1f).fillMaxHeight(),
            meter = if (top > 0.dp) ({ meter?.value }) else null
        )
    }
}

private val Channel.shortLabel: Int
    get() = if (this == Channel.LEFT) R.string.eq_channel_left_short else R.string.eq_channel_right_short

@Composable
private fun EqHeader(
    viewModel: MainViewModel,
    bands: BandSet,
    linked: Boolean,
    canFlatten: Boolean,
    onBands: (BandSet) -> Unit,
    onLinked: (Boolean) -> Unit,
    onFlatten: () -> Unit
) {
    // A phone has no room for one row: the picker takes its own above the band controls.
    BoxWithConstraints {
        val compact = maxWidth < COMPACT_WIDTH
        val controls: @Composable RowScope.() -> Unit = {
            SingleChoiceSegmentedButtonRow(modifier = if (compact) Modifier.weight(1f) else Modifier.width(280.dp)) {
                BandSet.entries.forEachIndexed { index, set ->
                    SegmentedButton(
                        selected = set == bands,
                        onClick = { onBands(set) },
                        shape = SegmentedButtonDefaults.itemShape(index, BandSet.entries.size),
                        icon = {}
                    ) { Text(set.count.toString()) }
                }
            }
            ChannelModeButton(linked, onLinked)
            FlattenButton(canFlatten, onFlatten)
        }
        val gap = Arrangement.spacedBy(8.dp)
        if (compact) {
            Column(verticalArrangement = gap) {
                PresetPicker(viewModel, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap, content = controls)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = gap) {
                PresetPicker(viewModel, modifier = Modifier.weight(1f))
                controls()
            }
        }
    }
}

/** Shows the channel mode in use; screen readers hear it as the state and what a tap does as the action. */
@Composable
private fun ChannelModeButton(linked: Boolean, onLinked: (Boolean) -> Unit) {
    val name = stringResource(R.string.eq_channel_mode)
    val mode = stringResource(if (linked) R.string.eq_mono else R.string.eq_stereo)
    val action = stringResource(if (linked) R.string.eq_split_channels else R.string.eq_link_channels)
    FilledTonalButton(
        onClick = { onLinked(!linked) },
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        modifier = Modifier.semantics {
            contentDescription = name
            stateDescription = mode
            onClick(label = action) {
                onLinked(!linked)
                true
            }
        }
    ) {
        Text(stringResource(if (linked) R.string.eq_mono else R.string.eq_stereo))
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_swap_vert), contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

/** Sets every band to 0 dB after asking, so that a stray tap loses nothing. */
@Composable
private fun FlattenButton(canFlatten: Boolean, onFlatten: () -> Unit) {
    var confirmFlatten by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { confirmFlatten = true }, enabled = canFlatten) {
        Icon(painterResource(R.drawable.ic_restart_alt), stringResource(R.string.eq_bands_flatten))
    }
    if (confirmFlatten) {
        AlertDialog(
            onDismissRequest = { confirmFlatten = false },
            title = { Text(stringResource(R.string.eq_flatten_title)) },
            text = { Text(stringResource(R.string.eq_flatten_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmFlatten = false
                    onFlatten()
                }) { Text(stringResource(R.string.eq_flatten_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFlatten = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

/** The preamp in one row under the bands: its slider around 0 dB, its value and its switch. */
@Composable
private fun Preamp(
    attenuator: Attenuator,
    valueDb: Double,
    locale: Locale,
    onValue: (Double) -> Unit,
    onEnabled: (Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(R.string.attenuator_title)
    val valueText = formatGain(valueDb, locale)
    // As wide as the widest value in the text size the user has set, so nothing is cut and the slider stays put.
    val valueStyle = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val valueWidth = with(LocalDensity.current) {
        listOf(-EqLimits.MAX_GAIN_DB, EqLimits.MAX_GAIN_DB).maxOf {
            measurer.measure(formatGain(it, locale), valueStyle).size.width
        }.toDp()
    }
    BoxWithConstraints(modifier = modifier) {
        val compact = maxWidth < COMPACT_WIDTH
        Row(
            modifier = Modifier.fillMaxWidth().height(TEXT_ROW),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .widthIn(min = MIN_TOUCH)
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onOpen)
                    .wrapContentHeight()
            )
            PreampSlider(
                value = valueDb,
                label = label,
                valueText = valueText,
                enabled = attenuator.enabled,
                onValue = onValue,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            Text(
                valueText,
                style = valueStyle,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.width(valueWidth)
            )
            Switch(
                checked = attenuator.enabled,
                onCheckedChange = onEnabled,
                modifier = Modifier.semantics { contentDescription = label }
            )
        }
    }
}

/** The smallest side of anything that can be tapped. */
private val MIN_TOUCH = 48.dp

/** How long the equalizer takes to appear or go when the effect is switched. */
private const val SWITCH_MS = 300

/** The equalizer slides by this fraction of its height while it appears. */
private const val SLIDE_PART = 12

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

@Composable
private fun MainSwitchHeader(
    viewModel: MainViewModel,
    settings: Settings,
    output: OutputDevice,
    backend: BackendState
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
            Text(outputTitle(output), style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(output.type.iconRes),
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

/** The name the listener knows the output by: the device's own name, else its kind. */
@Composable
fun outputTitle(output: OutputDevice): String = output.name ?: stringResource(output.type.labelRes)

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
