package io.github.icenux.ekval.ui.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.BandSet
import io.github.icenux.ekval.meter.BandLevels
import io.github.icenux.ekval.meter.METER_FLOOR_DB
import io.github.icenux.ekval.ui.formatDb
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/** How wide the fading edge is on a side where more bands lie. */
private val SCROLL_EDGE = 24.dp

/** The band rows' text shrinks to these sizes in narrow columns, never below the last. */
private val SMALLER_LABEL_SIZE = 11.sp
private val MIN_LABEL_SIZE = 10.sp

/** Room a band's text leaves free in its column, so that neighbours never touch. */
private val LABEL_GAP = 2.dp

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
    minColumn: Dp,
    modifier: Modifier = Modifier,
    withEffects: List<Double>? = null,
    meter: (() -> BandLevels?)? = null
) {
    val labels = rememberLabelStyles(bands, locale)
    BoxWithConstraints(modifier = modifier) {
        // A column is never narrower than its widest text in the smallest size; at a large font
        // size the bands scroll rather than cut a value.
        val columns = bandColumns(maxWidth, bands.count, maxOf(minColumn, labels.narrowest + LABEL_GAP))
        // Whole pixels: columns that fit must not add up to a few pixels more than the room and scroll.
        val columnWidth = with(LocalDensity.current) { floor(columns.width.toPx()).toDp() }
        val width = columnWidth * bands.count
        val style = labels.styleFor(columnWidth)
        val scroll = rememberScrollState()
        Column(modifier = Modifier.fillMaxHeight().horizontalScroll(scroll)) {
            if (meter != null) LevelRow(bands.count, width, meter)
            BandTexts(bands.count, columnWidth, style, selected, onExact) { formatGain(gains[it], locale) }
            Box(modifier = Modifier.width(width).weight(1f)) {
                BandCanvas(gains, selected, onSelect, onGain, Modifier.fillMaxSize(), withEffects)
                BandSemantics(bands, gains, columnWidth, locale, onGain)
            }
            BandTexts(bands.count, columnWidth, style, selected, null) { bandLabel(bands.frequencies[it], locale) }
        }
        // Bands that do not fit lie beyond a fading edge on the side that still scrolls.
        val card = MaterialTheme.colorScheme.surfaceContainer
        if (scroll.canScrollBackward) {
            ScrollEdge(listOf(card, Color.Transparent), Modifier.align(Alignment.CenterStart))
        }
        if (scroll.canScrollForward) {
            ScrollEdge(listOf(Color.Transparent, card), Modifier.align(Alignment.CenterEnd))
        }
    }
}

/** A strip that fades the bands out towards the edge of the card. */
@Composable
private fun ScrollEdge(colors: List<Color>, modifier: Modifier) {
    Box(
        modifier = modifier
            .width(SCROLL_EDGE)
            .fillMaxHeight()
            .background(Brush.horizontalGradient(colors))
    )
}

/**
 * A narrow bar above each band, lit from below up to its level from [METER_FLOOR_DB] to 0 dB, green,
 * then amber and red near the top, with the recent peak as a thin mark. It reads [levels] only while
 * drawing, so a new level redraws just the row.
 */
@Composable
private fun LevelRow(count: Int, width: Dp, levels: () -> BandLevels?) {
    val scheme = MaterialTheme.colorScheme
    val colors = if (scheme.background.luminance() < HALF) DarkMeter else LightMeter
    val unlit = scheme.outlineVariant.copy(alpha = UNLIT_ALPHA)
    // Moving bars mean nothing to a screen reader; the meter stays out of its way.
    Canvas(modifier = Modifier.width(width).height(METER_ROW).clearAndSetSemantics {}) {
        val shown = levels()
        val column = size.width / count
        val barWidth = minOf(METER_BAR_WIDTH.toPx(), column * METER_BAR_PART)
        val top = METER_GAP.toPx()
        val height = size.height - 2 * top
        val radius = CornerRadius(METER_RADIUS.toPx())
        fun y(db: Float) = top + height * (1f - ((db - METER_FLOOR_DB) / -METER_FLOOR_DB).coerceIn(0f, 1f))
        for (band in 0 until count) {
            val level = shown?.levelsDb?.getOrNull(band) ?: METER_FLOOR_DB
            val peak = shown?.peaksDb?.getOrNull(band) ?: METER_FLOOR_DB
            val left = band * column + (column - barWidth) / 2
            drawRoundRect(unlit, Offset(left, top), Size(barWidth, height), radius)
            var from = METER_FLOOR_DB
            for ((to, color) in listOf(WARM_DB to colors.safe, HOT_DB to colors.warm, 0f to colors.hot)) {
                if (level <= from) break
                val upper = y(minOf(level, to))
                drawRect(color, Offset(left, upper), Size(barWidth, y(from) - upper))
                from = to
            }
            if (peak > METER_FLOOR_DB) {
                val color = when {
                    peak > HOT_DB -> colors.hot
                    peak > WARM_DB -> colors.warm
                    else -> colors.safe
                }
                drawRect(color, Offset(left, y(peak)), Size(barWidth, PEAK_MARK.toPx()))
            }
        }
    }
}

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

/**
 * The text styles the band rows can take, widest first, with how wide the widest value or band
 * name is in each: the theme's, then smaller sizes without the extra letter spacing for narrow
 * columns, down to [MIN_LABEL_SIZE]. Measured in bold, as the selected band shows it, and with the
 * font size the user has set.
 */
private class LabelStyles(private val widths: List<Pair<TextStyle, Dp>>) {
    /** How wide the texts are in the smallest style. */
    val narrowest: Dp get() = widths.last().second

    /** The largest style whose texts fit [columnWidth]; the smallest when none does. */
    fun styleFor(columnWidth: Dp): TextStyle =
        (widths.firstOrNull { (_, width) -> width + LABEL_GAP <= columnWidth } ?: widths.last()).first
}

@Composable
private fun rememberLabelStyles(bands: BandSet, locale: Locale): LabelStyles {
    val base = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(bands, locale, base, density) {
        val texts = listOf(formatGain(EqLimits.MAX_GAIN_DB, locale), formatGain(-EqLimits.MAX_GAIN_DB, locale)) +
            bands.frequencies.map { bandLabel(it, locale) }
        val styles = listOf(base) + listOf(SMALLER_LABEL_SIZE, MIN_LABEL_SIZE).map {
            base.copy(fontSize = it, letterSpacing = 0.sp)
        }
        LabelStyles(
            styles.map { style ->
                val bold = style.copy(fontWeight = FontWeight.Bold)
                style to with(density) { texts.maxOf { measurer.measure(it, bold).size.width }.toDp() }
            }
        )
    }
}

@Composable
private fun BandTexts(
    count: Int,
    columnWidth: Dp,
    style: TextStyle,
    selected: Int,
    onClick: ((Int) -> Unit)?,
    text: (Int) -> String
) {
    Row {
        for (index in 0 until count) {
            val chosen = index == selected
            Text(
                text(index),
                style = style,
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
 * The preamp: a horizontal slider on the same ±12 dB scale as the bands, with 0 dB in the middle.
 * The fill runs from 0 dB to the thumb, so raising and lowering read the same way. Switched off, it
 * is greyed and does not move.
 */
@Composable
fun PreampSlider(
    value: Double,
    label: String,
    valueText: String,
    enabled: Boolean,
    onValue: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val change by rememberUpdatedState(onValue)
    val max = EqLimits.MAX_GAIN_DB.toFloat()
    val active = if (enabled) scheme.primary else scheme.onSurface.copy(alpha = DISABLED_ALPHA)
    Canvas(
        modifier = modifier
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), -max..max)
                if (enabled) {
                    setProgress { target ->
                        change(EqLimits.roundGain(target.toDouble()))
                        true
                    }
                } else {
                    disabled()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val pad = PREAMP_PAD.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    change(gainAtX(down.position.x, size.width.toFloat(), pad))
                    drag(down.id) { moved ->
                        moved.consume()
                        change(gainAtX(moved.position.x, size.width.toFloat(), pad))
                    }
                }
            }
    ) {
        val y = size.height / 2
        val track = 4.dp.toPx()
        val pad = PREAMP_PAD.toPx()
        fun x(db: Double) = xOfGain(db, size.width, pad)
        drawLine(
            scheme.outlineVariant,
            Offset(x(-EqLimits.MAX_GAIN_DB), y),
            Offset(x(EqLimits.MAX_GAIN_DB), y),
            track,
            StrokeCap.Round
        )
        drawLine(
            scheme.outline,
            Offset(x(0.0), y - ZERO_TICK.toPx()),
            Offset(x(0.0), y + ZERO_TICK.toPx()),
            1.dp.toPx()
        )
        drawLine(active, Offset(x(0.0), y), Offset(x(value), y), track, StrokeCap.Round)
        drawCircle(scheme.surfaceContainer, radius = 10.dp.toPx(), center = Offset(x(value), y))
        drawCircle(active, radius = 8.dp.toPx(), center = Offset(x(value), y))
    }
}

/** The gain at [x] along a preamp slider [width] wide with [pad] free at each end. */
internal fun gainAtX(x: Float, width: Float, pad: Float): Double {
    val fraction = ((x - pad) / (width - 2 * pad)).coerceIn(0f, 1f)
    val max = EqLimits.MAX_GAIN_DB
    return EqLimits.roundGain(-max + fraction * 2 * max)
}

/** Where [db] lies along a preamp slider, the inverse of [gainAtX]. */
internal fun xOfGain(db: Double, width: Float, pad: Float): Float {
    val max = EqLimits.MAX_GAIN_DB
    return pad + ((db + max) / (2 * max)).toFloat() * (width - 2 * pad)
}

/**
 * A line of the dB scale: "+12.0 dB", or with [whole] "+12 dB", which leaves a phone more room for
 * the bands. The lines lie on whole decibels, so both say the same.
 */
internal fun scaleLabel(db: Double, locale: Locale, whole: Boolean): String {
    if (!whole) return formatDb(db, locale)
    val value = db.roundToInt()
    return String.format(locale, if (value > 0) "%+d dB" else "%d dB", value).replace('-', '\u2212')
}

/**
 * The dB scale beside the surface, level with its grid lines; [title] names the channel above it.
 * With [whole] its lines leave out the decimal ([scaleLabel]).
 */
@Composable
fun GainScale(title: String?, modifier: Modifier = Modifier, top: Dp = 0.dp, whole: Boolean = false) {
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
                val layout = measurer.measure(scaleLabel(db, locale, whole), style)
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

/** Room at each end of the preamp slider for its thumb. */
private val PREAMP_PAD = 12.dp
private const val DISABLED_ALPHA = 0.38f
private const val KILO = 1000.0
private val CURVE_WIDTH = 2.5.dp
private const val HALF = 0.5f
private const val PAD_FRACTION = 0.04f
private const val HALO_ALPHA = 0.25f
private const val AREA_ALPHA = 0.14f
private const val GRID_ALPHA = 0.6f
private val GRID_DB = listOf(12.0, 6.0, 0.0, -6.0, -12.0)

/** Height of the level meter above the bands; the preamp and the scale leave the same room. */
val METER_ROW = 40.dp
private val METER_GAP = 4.dp
private val METER_BAR_WIDTH = 24.dp
private const val METER_BAR_PART = 0.4f
private val METER_RADIUS = 2.dp
private val PEAK_MARK = 2.dp
private const val UNLIT_ALPHA = 0.5f

/**
 * The meter's colours are fixed, not the theme's: green, amber and red carry a meaning the
 * accent of a theme would lose. Each has a shade for light and one for dark backgrounds.
 */
private class MeterColors(val safe: Color, val warm: Color, val hot: Color)

private val LightMeter = MeterColors(Color(0xFF2E9E3E), Color(0xFFD99000), Color(0xFFD32F2F))
private val DarkMeter = MeterColors(Color(0xFF5BD46A), Color(0xFFFFC233), Color(0xFFFF5449))

/** The meter turns the warning colours above these levels. */
private const val WARM_DB = -12f
private const val HOT_DB = -3f
