package io.github.icenux.ekval.ui.eq

import io.github.icenux.ekval.audio.dsp.MAX_FREQUENCY_HZ
import io.github.icenux.ekval.audio.dsp.MIN_FREQUENCY_HZ
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.PostEq
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** The two stages of the EQ: headphone correction and the user's own sound. */
enum class Stage { PRE, POST }

/** Limits of the EQ editor. */
object EqLimits {
    const val MAX_GAIN_DB = 12.0
    private const val SIGNIFICANT_DIGITS = 3
    private const val GAIN_STEPS_PER_DB = 10.0

    /** Frequencies are kept to three significant digits: 1.23 kHz, 98.7 Hz. */
    fun roundFrequency(hz: Double): Double {
        val clamped = hz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
        val scale = 10.0.pow(floor(log10(clamped)) - (SIGNIFICANT_DIGITS - 1))
        return ((clamped / scale).roundToLong() * scale).coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
    }

    /** Gains are kept to a tenth of a decibel within the editor's range. */
    fun roundGain(db: Double): Double =
        ((db * GAIN_STEPS_PER_DB).roundToLong() / GAIN_STEPS_PER_DB).coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)
}

private val logSpan = ln(MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ)

/** Position of [hz] on the logarithmic frequency axis, 0 at 20 Hz and 1 at 20 kHz. */
fun frequencyToFraction(hz: Double): Float =
    (ln(hz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ) / MIN_FREQUENCY_HZ) / logSpan).toFloat()

/** The frequency at [fraction] of the logarithmic axis. */
fun fractionToFrequency(fraction: Float): Double =
    MIN_FREQUENCY_HZ * (MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ).pow(fraction.coerceIn(0f, 1f).toDouble())

fun PostEq.withNodes(channel: Channel, nodes: List<EqNode>): PostEq =
    if (linked || channel == Channel.LEFT) copy(left = nodes) else copy(right = nodes)

/** Splits the channels; the right channel starts as a copy of the shared curve. */
fun PostEq.unlinked(): PostEq = copy(linked = false, right = left)

/** Joins the channels again; the left channel's curve applies to both. */
fun PostEq.relinked(): PostEq = copy(linked = true, right = emptyList())
