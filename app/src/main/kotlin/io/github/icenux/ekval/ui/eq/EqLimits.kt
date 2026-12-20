package io.github.icenux.ekval.ui.eq

import io.github.icenux.ekval.data.model.PostEq
import kotlin.math.roundToLong

/** Limits of the EQ editor. */
object EqLimits {
    const val MAX_GAIN_DB = PostEq.MAX_GAIN_DB
    private const val GAIN_STEPS_PER_DB = 10.0

    /** Gains are kept to a tenth of a decibel within the editor's range. */
    fun roundGain(db: Double): Double =
        ((db * GAIN_STEPS_PER_DB).roundToLong() / GAIN_STEPS_PER_DB).coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)
}

/** Splits the channels; the right channel starts as a copy of the shared curve. */
fun PostEq.unlinked(): PostEq = copy(linked = false, right = left)

/** Joins the channels again; the left channel's curve applies to both. */
fun PostEq.relinked(): PostEq = copy(linked = true, right = emptyList())
