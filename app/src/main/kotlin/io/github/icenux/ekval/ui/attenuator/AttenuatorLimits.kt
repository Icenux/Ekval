package io.github.icenux.ekval.ui.attenuator

import kotlin.math.roundToInt

/** Ranges of the attenuator and limiter controls. */
object AttenuatorLimits {
    /** The preamp moves by up to this much either way, like the bands of the EQ. */
    const val MAX_PREAMP_DB = 12f
    const val MIN_THRESHOLD_DB = -24f
    const val MIN_ATTACK_MS = 0.1f
    const val MAX_ATTACK_MS = 50f
    const val MIN_RELEASE_MS = 10f
    const val MAX_RELEASE_MS = 1000f
    private const val TENTHS = 10.0

    /** Values move in tenths: of a decibel, or of a millisecond below 10 ms and whole milliseconds above. */
    fun roundDb(value: Float): Double = (value * TENTHS).roundToInt() / TENTHS

    fun roundMs(value: Float): Double = if (value < TENTHS) roundDb(value) else value.roundToInt().toDouble()
}
