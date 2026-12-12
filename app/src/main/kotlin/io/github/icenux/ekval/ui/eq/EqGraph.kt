package io.github.icenux.ekval.ui.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.icenux.ekval.audio.dsp.EngineConfig
import io.github.icenux.ekval.data.model.EqNode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot

/** The colours of the graph, taken from the theme by the caller. */
data class GraphColors(
    val result: Color,
    val correction: Color,
    val node: Color,
    val selectedHalo: Color,
    val grid: Color,
    val label: Color
)

/** What the graph draws: the curves the effect plays and the nodes the user can drag. */
class GraphModel(
    val config: EngineConfig,
    /** Separate left and right curves; the right one is drawn dashed. */
    val splitChannels: Boolean,
    /** Draw the headphone correction on its own, in the pre-EQ colour. */
    val showCorrection: Boolean,
    val nodes: List<EqNode>,
    val selected: Int
) {
    private fun bandAt(frequencyHz: Double): Int {
        val cutoffs = config.cutoffsHz
        val index = cutoffs.indexOfFirst { it >= frequencyHz }
        return if (index < 0) cutoffs.lastIndex else index
    }

    /** The gain the effect really applies at [frequencyHz]: pre-EQ plus post-EQ of [channel]'s band. */
    fun resultDb(channel: Int, frequencyHz: Double): Double {
        val band = bandAt(frequencyHz)
        return (config.preEqDb[channel][band] + config.postEqDb[channel][band]).toDouble()
    }

    fun correctionDb(frequencyHz: Double): Double = config.preEqDb[0][bandAt(frequencyHz)].toDouble()

    /** The vertical range in dB: at least ±12, widened in steps of 6 dB to fit every curve and node. */
    val rangeDb: Double by lazy {
        var peak = nodes.maxOfOrNull { abs(it.gainDb) } ?: 0.0
        for (step in 0..SAMPLES) {
            val f = fractionToFrequency(step.toFloat() / SAMPLES)
            peak = maxOf(peak, abs(resultDb(0, f)), abs(resultDb(1, f)), abs(correctionDb(f)))
        }
        (ceil(peak / RANGE_STEP_DB) * RANGE_STEP_DB).coerceIn(MIN_RANGE_DB, MAX_RANGE_DB)
    }

    companion object {
        const val SAMPLES = 160
        private const val RANGE_STEP_DB = 6.0
        private const val MIN_RANGE_DB = 12.0
        private const val MAX_RANGE_DB = 30.0
    }
}

private val gridFrequencies = listOf(20.0, 100.0, 1_000.0, 10_000.0, 20_000.0)
private val gridLabels = listOf("20", "100", "1k", "10k", "20k")

/** Maps between graph coordinates and frequency/gain. */
private class GraphFrame(val plot: Rect, val rangeDb: Double) {
    fun x(frequencyHz: Double) = plot.left + frequencyToFraction(frequencyHz) * plot.width
    fun y(gainDb: Double) = plot.center.y - (gainDb / rangeDb).toFloat() * plot.height / 2f
    fun frequencyAt(x: Float): Double = fractionToFrequency((x - plot.left) / plot.width)
    fun gainAt(y: Float): Double = (plot.center.y - y) / (plot.height / 2f) * rangeDb
}

/**
 * The response graph. Nodes can be dragged; a touch away from every node is left to the page,
 * so the page still scrolls.
 */
@Composable
fun EqGraph(
    model: GraphModel,
    colors: GraphColors,
    editable: Boolean,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, node: EqNode) -> Int,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = remember(colors.label) { TextStyle(color = colors.label, fontSize = 11.sp) }
    val current by rememberUpdatedState(model)
    val move by rememberUpdatedState(onMove)
    val select by rememberUpdatedState(onSelect)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .pointerInput(editable) {
                if (!editable) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val frame = frameFor(Rect(0f, 0f, size.width.toFloat(), size.height.toFloat()), current.rangeDb)
                    var index = nearestNode(current.nodes, frame, down.position, 28.dp.toPx())
                    if (index < 0) return@awaitEachGesture
                    down.consume()
                    select(index)
                    drag(down.id) { change ->
                        change.consume()
                        val node = EqNode(
                            frequencyHz = EqLimits.roundFrequency(frame.frequencyAt(change.position.x)),
                            gainDb = EqLimits.roundGain(frame.gainAt(change.position.y))
                        )
                        index = move(index, node)
                    }
                }
            }
    ) {
        val frame = frameFor(Rect(Offset.Zero, size), model.rangeDb)
        drawGrid(frame, colors, measurer, labelStyle)
        if (model.showCorrection) {
            drawCurve(frame, colors.correction, dashed = false) { model.correctionDb(it) }
        }
        drawCurve(frame, colors.result, dashed = false) { model.resultDb(0, it) }
        if (model.splitChannels) drawCurve(frame, colors.result, dashed = true) { model.resultDb(1, it) }
        model.nodes.forEachIndexed { i, node ->
            val center = Offset(frame.x(node.frequencyHz), frame.y(node.gainDb))
            if (i == model.selected) drawCircle(colors.selectedHalo, radius = 16.dp.toPx(), center = center)
            drawCircle(colors.node, radius = (if (i == model.selected) 9 else 7).dp.toPx(), center = center)
        }
    }
}

private fun androidx.compose.ui.unit.Density.frameFor(bounds: Rect, rangeDb: Double): GraphFrame {
    val left = 36.dp.toPx()
    val pad = 14.dp.toPx()
    val bottom = 24.dp.toPx()
    return GraphFrame(Rect(bounds.left + left, bounds.top + pad, bounds.right - pad, bounds.bottom - bottom), rangeDb)
}

private fun nearestNode(nodes: List<EqNode>, frame: GraphFrame, position: Offset, radius: Float): Int {
    var best = -1
    var bestDistance = radius
    nodes.forEachIndexed { i, node ->
        val distance = hypot(frame.x(node.frequencyHz) - position.x, frame.y(node.gainDb) - position.y)
        if (distance <= bestDistance) {
            best = i
            bestDistance = distance
        }
    }
    return best
}

private fun DrawScope.drawGrid(frame: GraphFrame, colors: GraphColors, measurer: TextMeasurer, style: TextStyle) {
    val plot = frame.plot
    val stroke = 1.dp.toPx()
    val range = frame.rangeDb
    for (gain in listOf(range, range / 2, 0.0, -range / 2, -range)) {
        val y = frame.y(gain)
        drawLine(colors.grid, Offset(plot.left, y), Offset(plot.right, y), stroke)
        val text = if (gain > 0) "+${gain.toInt()}" else gain.toInt().toString().replace('-', '−')
        val layout = measurer.measure(text, style)
        drawText(layout, topLeft = Offset(4.dp.toPx(), y - layout.size.height / 2f))
    }
    gridFrequencies.forEachIndexed { i, frequency ->
        val x = frame.x(frequency)
        drawLine(colors.grid, Offset(x, plot.top), Offset(x, plot.bottom), stroke)
        val layout = measurer.measure(gridLabels[i], style)
        val left = (x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
        drawText(layout, topLeft = Offset(left, plot.bottom + 4.dp.toPx()))
    }
}

private fun DrawScope.drawCurve(frame: GraphFrame, color: Color, dashed: Boolean, gainAt: (Double) -> Double) {
    val plot = frame.plot
    val path = Path()
    // One point per pixel column, so the steps of the bass bands show as they are played.
    val columns = plot.width.toInt().coerceAtLeast(2)
    for (column in 0..columns) {
        val x = plot.left + column.toFloat()
        val y = frame.y(gainAt(frame.frequencyAt(x))).coerceIn(plot.top, plot.bottom)
        if (column == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())) else null
    drawPath(
        path,
        color,
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect)
    )
}

/** A read-only graph of a headphone correction: the file's curve dashed, what the effect plays solid. */
@Composable
fun CorrectionGraph(
    target: (Double) -> Double,
    played: (Double) -> Double,
    colors: GraphColors,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = remember(colors.label) { TextStyle(color = colors.label, fontSize = 11.sp) }
    val rangeDb = remember(target, played) {
        var peak = 0.0
        for (step in 0..GraphModel.SAMPLES) {
            val f = fractionToFrequency(step.toFloat() / GraphModel.SAMPLES)
            peak = maxOf(peak, abs(target(f)), abs(played(f)))
        }
        (ceil(peak / CORRECTION_RANGE_STEP_DB) * CORRECTION_RANGE_STEP_DB).coerceIn(
            CORRECTION_MIN_RANGE_DB,
            CORRECTION_MAX_RANGE_DB
        )
    }
    Canvas(modifier = modifier.fillMaxWidth().height(240.dp)) {
        val frame = frameFor(Rect(Offset.Zero, size), rangeDb)
        drawGrid(frame, colors, measurer, labelStyle)
        drawCurve(frame, colors.correction, dashed = false, gainAt = played)
        drawCurve(frame, colors.result, dashed = true, gainAt = target)
    }
}

private const val CORRECTION_RANGE_STEP_DB = 6.0
private const val CORRECTION_MIN_RANGE_DB = 12.0
private const val CORRECTION_MAX_RANGE_DB = 30.0
