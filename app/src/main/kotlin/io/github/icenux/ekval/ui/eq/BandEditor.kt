package io.github.icenux.ekval.ui.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.BandSet
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.formatDb
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val sliderHeight = 200.dp
private val minColumnWidth = 44.dp

/** A band's centre as graphic equalisers print it: "31.5", "250", "1k", "1.25k", "12.5k". */
fun bandLabel(hz: Double, locale: Locale): String {
    val format = DecimalFormat("0.##", DecimalFormatSymbols.getInstance(locale))
    return if (hz >= KILO) format.format(hz / KILO) + "k" else format.format(hz)
}

/** A band's centre with its unit, for text and screen readers: "31.5 Hz", "1.25 kHz". */
fun bandName(hz: Double, locale: Locale): String =
    bandLabel(hz, locale).let { if (it.endsWith("k")) it.dropLast(1) + " kHz" else "$it Hz" }

/** The graphic EQ: how many bands, one vertical slider per band, and fine steps for the selected one. */
@Composable
fun GraphicEqCard(
    bands: BandSet,
    gains: List<Double>,
    selected: Int,
    channelTag: Channel?,
    locale: Locale,
    onBands: (BandSet) -> Unit,
    onSelect: (Int) -> Unit,
    onGain: (index: Int, gainDb: Double) -> Unit,
    onFlatten: () -> Unit
) {
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.eq_bands_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(8.dp))
            ChannelTag(channelTag)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onFlatten, enabled = gains.any { it != 0.0 }) {
                Icon(painterResource(R.drawable.ic_restart_alt), stringResource(R.string.eq_bands_flatten))
            }
        }
        BandCountSelector(bands, onBands)
        SliderBank(bands, gains, selected, locale, onSelect, onGain)
        SelectedBand(bands, gains, selected, locale, onGain)
    }
}

@Composable
private fun ChannelTag(channelTag: Channel?) {
    val tag = when (channelTag) {
        null -> stringResource(R.string.eq_stage_post)
        Channel.LEFT -> stringResource(R.string.eq_band_tag_left)
        Channel.RIGHT -> stringResource(R.string.eq_band_tag_right)
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Text(
            tag,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun BandCountSelector(bands: BandSet, onBands: (BandSet) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        Text(
            stringResource(R.string.eq_bands_count),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            BandSet.entries.forEachIndexed { index, set ->
                SegmentedButton(
                    selected = set == bands,
                    onClick = { onBands(set) },
                    shape = SegmentedButtonDefaults.itemShape(index, BandSet.entries.size)
                ) { Text(set.count.toString()) }
            }
        }
    }
}

@Composable
private fun SliderBank(
    bands: BandSet,
    gains: List<Double>,
    selected: Int,
    locale: Locale,
    onSelect: (Int) -> Unit,
    onGain: (Int, Double) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        val fitted = maxWidth / bands.count
        val columnWidth = if (fitted < minColumnWidth) minColumnWidth else fitted
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            bands.frequencies.forEachIndexed { index, frequency ->
                val color = if (index == selected) colors.primary else colors.onSurfaceVariant
                val label = bandLabel(frequency, locale)
                Column(modifier = Modifier.width(columnWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        formatDb(gains[index], locale).removeSuffix(" dB"),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        color = color
                    )
                    VerticalGainSlider(
                        gainDb = gains[index],
                        selected = index == selected,
                        description = stringResource(R.string.eq_band_slider, bandName(frequency, locale)),
                        valueText = formatDb(gains[index], locale),
                        onTouch = { onSelect(index) },
                        onChange = { onGain(index, it) }
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        color = color
                    )
                }
            }
        }
    }
}

/** A slider from −12 to +12 dB; the bar grows from 0 dB, so boosts and cuts read at a glance. */
@Composable
private fun VerticalGainSlider(
    gainDb: Double,
    selected: Boolean,
    description: String,
    valueText: String,
    onTouch: () -> Unit,
    onChange: (Double) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onChange)
    val touch by rememberUpdatedState(onTouch)
    val max = EqLimits.MAX_GAIN_DB
    Canvas(
        modifier = Modifier
            .width(minColumnWidth)
            .height(sliderHeight)
            .semantics {
                contentDescription = description
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(gainDb.toFloat(), (-max).toFloat()..max.toFloat())
                setProgress { value ->
                    change(EqLimits.roundGain(value.toDouble()))
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    touch()
                    change(gainAtY(down.position.y, size.height.toFloat()))
                    drag(down.id) { moved ->
                        moved.consume()
                        change(gainAtY(moved.position.y, size.height.toFloat()))
                    }
                }
            }
    ) {
        val pad = size.height * PAD_FRACTION
        val x = size.width / 2f
        fun y(db: Double) = pad + ((max - db) / (2 * max)).toFloat() * (size.height - 2 * pad)
        val track = 4.dp.toPx()
        val tick = 8.dp.toPx()
        drawLine(colors.outlineVariant, Offset(x, pad), Offset(x, size.height - pad), track, StrokeCap.Round)
        drawLine(colors.outline, Offset(x - tick, y(0.0)), Offset(x + tick, y(0.0)), 1.dp.toPx())
        if (gainDb != 0.0) drawLine(colors.primary, Offset(x, y(0.0)), Offset(x, y(gainDb)), track, StrokeCap.Round)
        val thumb = Offset(x, y(gainDb))
        if (selected) drawCircle(colors.primary.copy(alpha = HALO_ALPHA), radius = 16.dp.toPx(), center = thumb)
        drawCircle(colors.primary, radius = (if (selected) 9 else 7).dp.toPx(), center = thumb)
    }
}

/** The gain at height [y] of a slider [height] tall, rounded like every other gain. */
internal fun gainAtY(y: Float, height: Float): Double {
    val pad = height * PAD_FRACTION
    val fraction = ((y - pad) / (height - 2 * pad)).coerceIn(0f, 1f)
    val max = EqLimits.MAX_GAIN_DB
    return EqLimits.roundGain(max - fraction * 2 * max)
}

/** The selected band with steps of a tenth of a decibel and a reset to 0 dB. */
@Composable
private fun SelectedBand(
    bands: BandSet,
    gains: List<Double>,
    selected: Int,
    locale: Locale,
    onGain: (Int, Double) -> Unit
) {
    if (selected !in gains.indices) return
    val gain = gains[selected]
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(
                R.string.eq_band_value,
                bandName(bands.frequencies[selected], locale),
                formatDb(gain, locale)
            ),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { onGain(selected, EqLimits.roundGain(gain - STEP_DB)) },
            enabled =
                gain > -EqLimits.MAX_GAIN_DB
        ) {
            Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.eq_band_lower))
        }
        IconButton(
            onClick = { onGain(selected, EqLimits.roundGain(gain + STEP_DB)) },
            enabled =
                gain < EqLimits.MAX_GAIN_DB
        ) {
            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.eq_band_raise))
        }
        IconButton(onClick = { onGain(selected, 0.0) }, enabled = gain != 0.0) {
            Icon(painterResource(R.drawable.ic_restart_alt), stringResource(R.string.eq_band_reset))
        }
    }
}

private const val KILO = 1000.0
private const val PAD_FRACTION = 0.06f
private const val STEP_DB = 0.1
private const val HALO_ALPHA = 0.25f
