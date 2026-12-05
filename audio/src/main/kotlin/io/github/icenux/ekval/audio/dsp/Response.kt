package io.github.icenux.ekval.audio.dsp

/** A magnitude response: gain in decibels as a function of frequency. */
fun interface Response {
    fun gainDb(frequencyHz: Double): Double

    operator fun plus(other: Response): Response = Response { gainDb(it) + other.gainDb(it) }

    companion object {
        val Flat = Response { 0.0 }
    }
}

/** The audible range the app works with. */
const val MIN_FREQUENCY_HZ = 20.0
const val MAX_FREQUENCY_HZ = 20_000.0
