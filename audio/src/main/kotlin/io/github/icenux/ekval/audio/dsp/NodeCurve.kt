package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.EqNode
import kotlin.math.ln

/**
 * The curve of an EQ made of nodes: a smooth line through every node on a logarithmic frequency
 * axis. It returns to 0 dB at both ends of the audible range unless a node sits on the edge, and
 * it never overshoots between nodes (monotone cubic interpolation).
 */
fun nodeCurve(nodes: List<EqNode>): Response {
    if (nodes.isEmpty()) return Response.Flat
    val byFrequency = sortedMapOf<Double, Double>()
    for (node in nodes) {
        byFrequency[node.frequencyHz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)] = node.gainDb
    }
    if (byFrequency.firstKey() > MIN_FREQUENCY_HZ) byFrequency[MIN_FREQUENCY_HZ] = 0.0
    if (byFrequency.lastKey() < MAX_FREQUENCY_HZ) byFrequency[MAX_FREQUENCY_HZ] = 0.0
    val xs = byFrequency.keys.map { ln(it) }.toDoubleArray()
    val ys = byFrequency.values.toDoubleArray()
    val curve = MonotoneCubic(xs, ys)
    return Response { curve.valueAt(ln(it.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ))) }
}

/** AutoEq GraphicEQ: straight lines between points on a logarithmic axis, constant beyond the ends. */
fun graphicCurve(points: List<EqNode>): Response {
    val sorted = points.filter { it.frequencyHz > 0.0 }.sortedBy { it.frequencyHz }
    if (sorted.isEmpty()) return Response.Flat
    val xs = sorted.map { ln(it.frequencyHz) }.toDoubleArray()
    val ys = sorted.map { it.gainDb }.toDoubleArray()
    return Response { frequency ->
        val x = ln(frequency.coerceAtLeast(Double.MIN_VALUE))
        when {
            x <= xs.first() -> ys.first()

            x >= xs.last() -> ys.last()

            else -> {
                val upper = xs.indexOfFirst { it >= x }
                val lower = upper - 1
                val span = xs[upper] - xs[lower]
                if (span <= 0.0) ys[upper] else ys[lower] + (ys[upper] - ys[lower]) * (x - xs[lower]) / span
            }
        }
    }
}

/**
 * Piecewise cubic Hermite interpolation with Fritsch–Carlson slopes, flat at both ends.
 * [xs] must be strictly increasing and have at least two points.
 */
internal class MonotoneCubic(private val xs: DoubleArray, private val ys: DoubleArray) {
    private val slopes = DoubleArray(xs.size)

    init {
        require(xs.size == ys.size && xs.size >= 2) { "need at least two points" }
        for (i in 1 until xs.size - 1) {
            val before = xs[i] - xs[i - 1]
            val after = xs[i + 1] - xs[i]
            val slopeBefore = (ys[i] - ys[i - 1]) / before
            val slopeAfter = (ys[i + 1] - ys[i]) / after
            slopes[i] = if (slopeBefore * slopeAfter <= 0.0) {
                0.0
            } else {
                val weightBefore = 2 * after + before
                val weightAfter = after + 2 * before
                (weightBefore + weightAfter) / (weightBefore / slopeBefore + weightAfter / slopeAfter)
            }
        }
    }

    fun valueAt(x: Double): Double {
        if (x <= xs.first()) return ys.first()
        if (x >= xs.last()) return ys.last()
        var i = xs.indexOfFirst { it > x } - 1
        if (i < 0) i = 0
        val width = xs[i + 1] - xs[i]
        val t = (x - xs[i]) / width
        val t2 = t * t
        val t3 = t2 * t
        return (2 * t3 - 3 * t2 + 1) * ys[i] +
            (t3 - 2 * t2 + t) * width * slopes[i] +
            (-2 * t3 + 3 * t2) * ys[i + 1] +
            (t3 - t2) * width * slopes[i + 1]
    }
}
