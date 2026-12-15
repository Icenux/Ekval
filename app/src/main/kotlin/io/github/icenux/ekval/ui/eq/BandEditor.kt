package io.github.icenux.ekval.ui.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.BandSet
import io.github.icenux.ekval.meter.BandLevels
import io.github.icenux.ekval.meter.METER_FLOOR_DB
import io.github.icenux.ekval.ui.formatDb
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt

/** Narrower columns than this scroll sideways instead of squeezing the sliders. */
private val minColumnWidth = 30.dp

/** A band's centre as graphic equalisers print it: "31.5", "250", "1k", "1.25k", "12.5k". */
fun bandLabel(hz: Double, locale: Locale): String {
    val format = DecimalFormat("0.##", DecimalFormatSymbols.getInstance(locale))
    return if (hz >= KILO) format.format(hz / KILO) + "k" else format.format(hz)
}

/** A band's centre with its unit, for text and screen readers: "31.5 Hz", "1.25 kHz". */
fun bandName(hz: Double, locale: Locale): String =
    bandLabel(hz, locale).let { if (it.endsWith("k")) it.dropLast(1) + " kHz" else "$it Hz" }

/** The gain at height [y] of a slider [height] tall, rounded like every other gain. */
internal fun gainAtY(y: Float, height: Float): Double {
    val pad = height * PAD_FRACTION
    val fraction = ((y - pad) / (height - 2 * pad)).coerceIn(0f, 1f)
    val max = EqLimits.MAX_GAIN_DB
    return EqLimits.roundGain(max - fraction * 2 * max)
}

/** Height of [db] in a slider [height] tall, the inverse of [gainAtY]. */
internal fun yOfGain(db: Double, height: Float): Float {
    val pad = height * PAD_FRACTION
    val max = EqLimits.MAX_GAIN_DB
    return pad + ((max - db) / (2 * max)).toFloat() * (height - 2 * pad)
}

/** Colours of the band surface. */
class SurfaceColors(
    val curve: Color,
    val area: Color,
    val track: Color,
    val grid: Color,
    val zero: Color,
    val thumbRim: Color,
    /** The dashed line of what plays with the effects. */
    val effects: Color = curve
)

/**
 * The graphic EQ as one surface: a slider per band whose thumbs are the points of the curve.
 * The value above a band opens exact entry; the label below names the band.
 */
@Composable
fun BandSurface(
    bands: BandSet,
    gains: List<Double>,
    selected: Int,
    locale: Locale,
    onSelect: (Int) -> Unit,
    onGain: (index: Int, gainDb: Double) -> Unit,
    onExact: (Int) -> Unit,
    modifier: Modifier = Modifier,
    withEffects: List<Double>? = null,
    meter: (() -> BandLevels?)? = null
) {
    BoxWithConstraints(modifier = modifier) {
        val fitted = maxWidth / bands.count
        val columnWidth = if (fitted < minColumnWidth) minColumnWidth else fitted
        val width = columnWidth * bands.count
        Column(modifier = Modifier.fillMaxHeight().horizontalScroll(rememberScrollState())) {
            if (meter != null) LevelRow(bands.count, width, meter)
            BandTexts(bands.count, columnWidth, selected, onExact) { formatGain(gains[it], locale) }
            Box(modifier = Modifier.width(width).weight(1f)) {
                BandCanvas(gains, selected, onSelect, onGain, Modifier.fillMaxSize(), withEffects)
                BandSemantics(bands, gains, columnWidth, locale, onGain)
            }
            BandTexts(bands.count, columnWidth, selected, null) { bandLabel(bands.frequencies[it], locale) }
        }
    }
}

/**
 * A row of lit segments above each band: its level from [METER_FLOOR_DB] to 0 dB, with the recent
 * peak as one segment above. It reads [levels] only while drawing, so a new level redraws just the row.
 */
@Composable
private fun LevelRow(count: Int, width: Dp, levels: () -> BandLevels?) {
    val scheme = MaterialTheme.colorScheme
    val colors = if (scheme.background.luminance() < HALF) DarkMeter else LightMeter
    Canvas(modifier = Modifier.width(width).height(METER_ROW)) {
        val shown = levels()
        val column = size.width / count
        val inset = METER_INSET.toPx()
        val gap = SEGMENT_GAP.toPx()
        val bar = METER_BAR.toPx()
        val top = (size.height - bar) / 2
        val cell = column - 2 * inset
        val segments = ((cell + gap) / (SEGMENT.toPx() + gap)).toInt().coerceAtLeast(1)
        val segment = (cell - (segments - 1) * gap) / segments
        for (band in 0 until count) {
            val level = shown?.levelsDb?.getOrNull(band) ?: METER_FLOOR_DB
            val peak = shown?.peaksDb?.getOrNull(band) ?: METER_FLOOR_DB
            val lit = segmentsFor(level, segments)
            val peakSegment = segmentsFor(peak, segments) - 1
            for (k in 0 until segments) {
                val topDb = METER_FLOOR_DB * (1f - (k + 1f) / segments)
                val color = when {
                    k >= lit && k != peakSegment -> scheme.outlineVariant.copy(alpha = UNLIT_ALPHA)
                    topDb > HOT_DB -> colors.hot
                    topDb > WARM_DB -> colors.warm
                    else -> colors.safe
                }
                drawRoundRect(
                    color,
                    topLeft = Offset(band * column + inset + k * (segment + gap), top),
                    size = Size(segment, bar),
                    cornerRadius = CornerRadius(SEGMENT_RADIUS.toPx())
                )
            }
        }
    }
}

private fun segmentsFor(db: Float, segments: Int): Int =
    ((db - METER_FLOOR_DB) / -METER_FLOOR_DB * segments).roundToInt().coerceIn(0, segments)

/** "−2,6", "+3,0", "0,0": the value above a band, without the unit the scale already gives. */
fun formatGain(db: Double, locale: Locale): String = formatDb(db, locale).removeSuffix(" dB")

/** One accessible slider per band over the drawn surface, for screen readers and switch access. */
@Composable
private fun BandSemantics(
    bands: BandSet,
    gains: List<Double>,
    columnWidth: Dp,
    locale: Locale,
    onGain: (Int, Double) -> Unit
) {
    Row(modifier = Modifier.fillMaxHeight()) {
        for (index in 0 until bands.count) {
            val label = stringResource(R.string.eq_band_slider, bandName(bands.frequencies[index], locale))
            val value = formatDb(gains[index], locale)
            val max = EqLimits.MAX_GAIN_DB.toFloat()
            Box(
                modifier = Modifier.width(columnWidth).fillMaxHeight().semantics {
                    contentDescription = label
                    stateDescription = value
                    progressBarRangeInfo = ProgressBarRangeInfo(gains[index].toFloat(), -max..max)
                    setProgress { target ->
                        onGain(index, EqLimits.roundGain(target.toDouble()))
                        true
                    }
                }
            )
        }
    }
}

@Composable
private fun BandTexts(count: Int, columnWidth: Dp, selected: Int, onClick: ((Int) -> Unit)?, text: (Int) -> String) {
    Row {
        for (index in 0 until count) {
            val chosen = index == selected
            Text(
                text(index),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .width(columnWidth)
                    .height(TEXT_ROW)
                    .then(if (onClick != null) Modifier.clickable(role = Role.Button) { onClick(index) } else Modifier)
                    .wrapContentHeight()
            )
        }
    }
}

@Composable
private fun BandCanvas(
    gains: List<Double>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onGain: (Int, Double) -> Unit,
    modifier: Modifier,
    withEffects: List<Double>?
) {
    val scheme = MaterialTheme.colorScheme
    val colors = SurfaceColors(
        curve = scheme.primary,
        area = scheme.primary.copy(alpha = AREA_ALPHA),
        track = scheme.outlineVariant,
        grid = scheme.outlineVariant.copy(alpha = GRID_ALPHA),
        zero = scheme.outline,
        thumbRim = scheme.surfaceContainer,
        effects = scheme.tertiary
    )
    val count = gains.size
    val gain by rememberUpdatedState(onGain)
    val select by rememberUpdatedState(onSelect)
    Canvas(
        modifier = modifier.pointerInput(count) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                // The band under the finger stays the one being dragged, wherever the finger goes.
                val index = (down.position.x / size.width * count).toInt().coerceIn(0, count - 1)
                select(index)
                gain(index, gainAtY(down.position.y, size.height.toFloat()))
                drag(down.id) { moved ->
                    moved.consume()
                    gain(index, gainAtY(moved.position.y, size.height.toFloat()))
                }
            }
        }
    ) {
        drawBands(gains, selected, colors, withEffects)
    }
}

private fun DrawScope.drawBands(gains: List<Double>, selected: Int, colors: SurfaceColors, withEffects: List<Double>?) {
    val step = size.width / gains.size
    fun x(index: Int) = step * (index + HALF)
    fun y(db: Double) = yOfGain(db, size.height)
    for (db in GRID_DB) {
        drawLine(if (db == 0.0) colors.zero else colors.grid, Offset(0f, y(db)), Offset(size.width, y(db)), 1.dp.toPx())
    }
    val track = 4.dp.toPx()
    gains.indices.forEach {
        drawLine(
            colors.track,
            Offset(x(it), y(EqLimits.MAX_GAIN_DB)),
            Offset(x(it), y(-EqLimits.MAX_GAIN_DB)),
            track,
            StrokeCap.Round
        )
    }
    val curve = smoothCurve(gains.indices.map { Offset(x(it), y(gains[it])) }, y(0.0), size.width)
    val area = Path().apply {
        addPath(curve)
        lineTo(size.width, y(0.0))
        lineTo(0f, y(0.0))
        close()
    }
    drawPath(area, colors.area)
    drawPath(curve, colors.curve, style = Stroke(width = CURVE_WIDTH.toPx(), cap = StrokeCap.Round))
    if (withEffects != null && withEffects.indices.any { withEffects[it] != gains[it] }) {
        val dash = 6.dp.toPx()
        drawPath(
            smoothCurve(withEffects.indices.map { Offset(x(it), y(withEffects[it])) }, y(0.0), size.width),
            colors.effects,
            style = Stroke(
                width = CURVE_WIDTH.toPx(),
                cap = StrokeCap.Round,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(dash, dash))
            )
        )
    }
    gains.indices.forEach { index ->
        val center = Offset(x(index), y(gains[index]))
        if (index == selected) drawCircle(colors.curve.copy(alpha = HALO_ALPHA), radius = 18.dp.toPx(), center = center)
        drawCircle(colors.thumbRim, radius = 10.dp.toPx(), center = center)
        drawCircle(colors.curve, radius = 8.dp.toPx(), center = center)
    }
}

/**
 * A smooth line through [points], from 0 dB at the left edge to 0 dB at the right edge. Each
 * segment leaves and reaches its points level, so the line never overshoots between bands.
 */
internal fun smoothCurve(points: List<Offset>, zeroY: Float, width: Float): Path = Path().apply {
    val all = listOf(Offset(0f, zeroY)) + points + Offset(width, zeroY)
    moveTo(all.first().x, all.first().y)
    for (i in 1 until all.size) {
        val from = all[i - 1]
        val to = all[i]
        val middle = (from.x + to.x) / 2
        cubicTo(middle, from.y, middle, to.y, to.x, to.y)
    }
}

/**
 * The preamp: a slider on the same ±12 dB scale as the bands, with 0 dB in the middle. The fill
 * runs from 0 dB to the thumb, so raising and lowering read the same way.
 */
@Composable
fun PreampSlider(
    value: Double,
    label: String,
    valueText: String,
    onValue: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onValue)
    val max = EqLimits.MAX_GAIN_DB.toFloat()
    Canvas(
        modifier = modifier
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), -max..max)
                setProgress { target ->
                    change(EqLimits.roundGain(target.toDouble()))
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    change(gainAtY(down.position.y, size.height.toFloat()))
                    drag(down.id) { moved ->
                        moved.consume()
                        change(gainAtY(moved.position.y, size.height.toFloat()))
                    }
                }
            }
    ) {
        val x = size.width / 2
        val track = 4.dp.toPx()
        fun y(db: Double) = yOfGain(db, size.height)
        drawLine(
            scheme.outlineVariant,
            Offset(x, y(EqLimits.MAX_GAIN_DB)),
            Offset(x, y(-EqLimits.MAX_GAIN_DB)),
            track,
            StrokeCap.Round
        )
        drawLine(
            scheme.outline,
            Offset(x - ZERO_TICK.toPx(), y(0.0)),
            Offset(x + ZERO_TICK.toPx(), y(0.0)),
            1.dp.toPx()
        )
        drawLine(scheme.primary, Offset(x, y(0.0)), Offset(x, y(value)), track, StrokeCap.Round)
        drawCircle(scheme.surfaceContainer, radius = 10.dp.toPx(), center = Offset(x, y(value)))
        drawCircle(scheme.primary, radius = 8.dp.toPx(), center = Offset(x, y(value)))
    }
}

/** The dB scale beside the surface, level with its grid lines; [title] names the channel above it. */
@Composable
fun GainScale(title: String?, modifier: Modifier = Modifier, top: Dp = 0.dp) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier = modifier) {
        Spacer(Modifier.height(top))
        Text(
            title.orEmpty(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.height(TEXT_ROW).wrapContentHeight()
        )
        Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
            for (db in GRID_DB) {
                val layout = measurer.measure(formatDb(db, locale), style)
                val y = yOfGain(db, size.height) - layout.size.height / 2f
                drawText(layout, topLeft = Offset(size.width - layout.size.width, y))
            }
        }
        Spacer(Modifier.height(TEXT_ROW))
    }
}

/**
 * Height of the value row above the sliders and of the label row below them. Values and the preamp's
 * label can be tapped, so the rows have the minimum touch height of 48 dp.
 */
val TEXT_ROW = 48.dp
private val ZERO_TICK = 8.dp
private const val KILO = 1000.0
private val CURVE_WIDTH = 2.5.dp
private const val HALF = 0.5f
private const val PAD_FRACTION = 0.04f
private const val HALO_ALPHA = 0.25f
private const val AREA_ALPHA = 0.14f
private const val GRID_ALPHA = 0.6f
private val GRID_DB = listOf(12.0, 6.0, 0.0, -6.0, -12.0)

/** Height of the level meter above the bands; the preamp and the scale leave the same room. */
val METER_ROW = 24.dp
private val METER_BAR = 12.dp
private val METER_INSET = 8.dp
private val SEGMENT = 6.dp
private val SEGMENT_GAP = 2.dp
private val SEGMENT_RADIUS = 1.5.dp
private const val UNLIT_ALPHA = 0.5f

/**
 * The meter's colours are fixed, not the theme's: green, amber and red carry a meaning the
 * accent of a theme would lose. Each has a shade for light and one for dark backgrounds.
 */
private class MeterColors(val safe: Color, val warm: Color, val hot: Color)

private val LightMeter = MeterColors(Color(0xFF2E9E3E), Color(0xFFD99000), Color(0xFFD32F2F))
private val DarkMeter = MeterColors(Color(0xFF5BD46A), Color(0xFFFFC233), Color(0xFFFF5449))

/** Segments above these levels turn the warning colours. */
private const val WARM_DB = -12f
private const val HOT_DB = -3f
