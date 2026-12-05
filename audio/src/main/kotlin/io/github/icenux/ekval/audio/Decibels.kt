package io.github.icenux.ekval.audio

import kotlin.math.log10
import kotlin.math.pow

private const val DB_PER_DECADE = 20.0

/** Converts a gain in decibels to a linear amplitude factor. */
fun decibelsToLinear(decibels: Double): Double = 10.0.pow(decibels / DB_PER_DECADE)

/** Converts a positive linear amplitude factor to decibels. */
fun linearToDecibels(linear: Double): Double {
    require(linear > 0.0) { "linear gain must be positive" }
    return DB_PER_DECADE * log10(linear)
}
