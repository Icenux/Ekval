package io.github.icenux.ekval.meter

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The lowest level the meter shows; quieter bands read as silent. */
const val METER_FLOOR_DB = -48f

/** The levels the meter shows, one per band, and the recent peak of each. */
class BandLevels(val levelsDb: FloatArray, val peaksDb: FloatArray)

/**
 * The level of each band in [fft], as the Visualizer reports it: bytes 0 and 1 are the real parts
 * at 0 Hz and at half the sampling rate, then the real and imaginary part of every bin in turn.
 * A band reaches halfway, on the log scale, to its neighbours; a band narrower than one bin takes
 * the bin at its centre. 0 dB is a full-scale sine.
 */
fun bandLevelsDb(fft: ByteArray, samplingRateHz: Double, frequencies: List<Double>): FloatArray {
    val bins = fft.size / 2
    val binHz = samplingRateHz / fft.size
    return FloatArray(frequencies.size) { i ->
        val centre = frequencies[i]
        val low = if (i > 0) sqrt(frequencies[i - 1] * centre) else centre * centre / sqrt(centre * frequencies[1])
        val high = if (i < frequencies.lastIndex) {
            sqrt(centre * frequencies[i + 1])
        } else {
            centre * centre / sqrt(frequencies[i - 1] * centre)
        }
        var first = ceil(low / binHz).toInt().coerceAtLeast(1)
        var last = floor(high / binHz).toInt().coerceAtMost(bins - 1)
        if (first > last) {
            first = (centre / binHz).roundToInt().coerceIn(1, bins - 1)
            last = first
        }
        var energy = 0.0
        for (k in first..last) {
            val re = fft[2 * k].toDouble()
            val im = fft[2 * k + 1].toDouble()
            energy += re * re + im * im
        }
        if (energy <=
            0.0
        ) {
            METER_FLOOR_DB
        } else {
            (POWER_DB * log10(energy / FULL_SCALE)).toFloat().coerceIn(METER_FLOOR_DB, 0f)
        }
    }
}

/**
 * Meter ballistics: a level rises at once and falls at [fallDbPerSecond]; a peak holds for
 * [holdMs] and then falls the same way.
 */
class Ballistics(private val fallDbPerSecond: Float = 24f, private val holdMs: Long = 1_500L) {
    private var shown = FloatArray(0)
    private var peaks = FloatArray(0)
    private var peakAt = LongArray(0)
    private var last = 0L

    fun update(levelsDb: FloatArray, nowMs: Long): BandLevels {
        if (shown.size != levelsDb.size) {
            shown = FloatArray(levelsDb.size) { METER_FLOOR_DB }
            peaks = FloatArray(levelsDb.size) { METER_FLOOR_DB }
            peakAt = LongArray(levelsDb.size)
            last = nowMs
        }
        val fall = fallDbPerSecond * (nowMs - last).coerceAtLeast(0L) / MS_PER_S
        last = nowMs
        for (i in levelsDb.indices) {
            shown[i] = maxOf(levelsDb[i], shown[i] - fall, METER_FLOOR_DB)
            if (shown[i] >= peaks[i]) {
                peaks[i] = shown[i]
                peakAt[i] = nowMs
            } else if (nowMs - peakAt[i] > holdMs) {
                peaks[i] = maxOf(shown[i], peaks[i] - fall)
            }
        }
        return BandLevels(shown.copyOf(), peaks.copyOf())
    }
}

/** The energy a full-scale sine leaves in the Visualizer's 8-bit spectrum. */
private const val FULL_SCALE = 128.0 * 128.0
private const val MS_PER_S = 1000f

/** Decibels of a power ratio. */
private const val POWER_DB = 10.0
