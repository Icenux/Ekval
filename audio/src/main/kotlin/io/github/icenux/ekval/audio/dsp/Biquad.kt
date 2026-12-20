package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The sample rate the shelves and bells of the effects are designed for. The response is
 * evaluated at this rate whatever the device plays at, so a profile sounds the same everywhere.
 */
const val FILTER_DESIGN_RATE_HZ = 48_000.0

/** Magnitude response of a cascade of parametric filters (RBJ audio EQ cookbook biquads). */
fun parametricCurve(filters: List<ParametricFilter>): Response {
    val sections = filters.filter { it.frequencyHz > 0.0 && it.q > 0.0 }.map(::biquad)
    if (sections.isEmpty()) return Response.Flat
    return Response { frequency -> sections.sumOf { it.gainDb(frequency) } }
}

internal class BiquadSection(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a0: Double,
    private val a1: Double,
    private val a2: Double
) {
    fun gainDb(frequencyHz: Double): Double {
        val w = 2 * PI * frequencyHz.coerceIn(0.0, FILTER_DESIGN_RATE_HZ / 2) / FILTER_DESIGN_RATE_HZ
        val cos1 = cos(w)
        val sin1 = sin(w)
        val cos2 = cos(2 * w)
        val sin2 = sin(2 * w)
        val numerator = squaredMagnitude(b0 + b1 * cos1 + b2 * cos2, b1 * sin1 + b2 * sin2)
        val denominator = squaredMagnitude(a0 + a1 * cos1 + a2 * cos2, a1 * sin1 + a2 * sin2)
        return POWER_DB * log10((numerator / denominator).coerceAtLeast(Double.MIN_VALUE))
    }

    private fun squaredMagnitude(real: Double, imaginary: Double) = real * real + imaginary * imaginary

    private companion object {
        const val POWER_DB = 10.0
    }
}

private const val AMPLITUDE_DB = 40.0

internal fun biquad(filter: ParametricFilter): BiquadSection {
    val a = 10.0.pow(filter.gainDb / AMPLITUDE_DB)
    val w = 2 * PI * filter.frequencyHz / FILTER_DESIGN_RATE_HZ
    val alpha = sin(w) / (2 * filter.q)
    val c = cos(w)
    val shelf = 2 * sqrt(a) * alpha
    return when (filter.type) {
        FilterType.PEAKING -> BiquadSection(
            1 + alpha * a,
            -2 * c,
            1 - alpha * a,
            1 + alpha / a,
            -2 * c,
            1 - alpha / a
        )

        FilterType.LOW_SHELF -> BiquadSection(
            a * ((a + 1) - (a - 1) * c + shelf),
            2 * a * ((a - 1) - (a + 1) * c),
            a * ((a + 1) - (a - 1) * c - shelf),
            (a + 1) + (a - 1) * c + shelf,
            -2 * ((a - 1) + (a + 1) * c),
            (a + 1) + (a - 1) * c - shelf
        )

        FilterType.HIGH_SHELF -> BiquadSection(
            a * ((a + 1) + (a - 1) * c + shelf),
            -2 * a * ((a - 1) + (a + 1) * c),
            a * ((a + 1) + (a - 1) * c - shelf),
            (a + 1) - (a - 1) * c + shelf,
            2 * ((a - 1) - (a + 1) * c),
            (a + 1) - (a - 1) * c - shelf
        )
    }
}
