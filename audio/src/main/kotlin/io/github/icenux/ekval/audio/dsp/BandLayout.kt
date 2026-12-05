package io.github.icenux.ekval.audio.dsp

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How the platform effect divides the spectrum.
 *
 * `DynamicsProcessing` works on FFT blocks: an EQ band is not a filter but a run of frequency
 * bins that share one gain. A band ends at the bin nearest to its cutoff frequency and the next
 * band starts at the following bin. This class picks the bands so that an arbitrary curve is
 * followed as closely as the block size allows: one band per bin in the bass, where bins are
 * far apart on a logarithmic axis, and logarithmically spaced bands higher up.
 */
class BandLayout private constructor(
    val sampleRate: Int,
    val blockSize: Int,
    /** Last bin of each band, strictly increasing; the last band ends at the Nyquist bin. */
    private val lastBins: IntArray
) {
    val bandCount: Int get() = lastBins.size

    private val binWidthHz: Double = sampleRate.toDouble() / blockSize

    /** The cutoff frequency to hand to the effect for [band]. */
    fun cutoffHz(band: Int): Float = if (band == bandCount - 1) {
        sampleRate / 2f
    } else {
        ((lastBins[band] + CUTOFF_MARGIN) * binWidthHz).toFloat()
    }

    /** The frequency that represents [band] when a curve is sampled into it. */
    fun centerHz(band: Int): Double {
        val first = if (band == 0) 0 else lastBins[band - 1] + 1
        // Bin 0 is DC and carries no audible content, so it does not count towards the centre.
        val low = first.coerceAtLeast(1) * binWidthHz
        val high = (lastBins[band] * binWidthHz).coerceAtLeast(low)
        return sqrt(low * high).coerceAtMost(MAX_FREQUENCY_HZ)
    }

    /** The band that plays [frequencyHz]. */
    fun bandAt(frequencyHz: Double): Int {
        val bin = (frequencyHz / binWidthHz).roundToInt().coerceIn(0, lastBins.last())
        val index = lastBins.binarySearch(bin)
        return if (index >= 0) index else -index - 1
    }

    /** One gain per band: [curve] sampled at each band's centre. */
    fun sample(curve: Response): DoubleArray = DoubleArray(bandCount) { curve.gainDb(centerHz(it)) }

    /** The response the effect really plays for the given band gains. */
    fun realized(gainsDb: DoubleArray): Response {
        require(gainsDb.size == bandCount) { "expected $bandCount gains, got ${gainsDb.size}" }
        return Response { gainsDb[bandAt(it)] }
    }

    companion object {
        const val MIN_BLOCK_SIZE = 8
        const val MAX_BLOCK_SIZE = 16_384
        private const val CUTOFF_MARGIN = 0.1
        private const val MAX_DIVISION_FACTOR = 8

        /**
         * The block size the effect chooses for a preferred frame duration: the frame length in
         * samples, rounded up to a power of two and limited to what the effect supports.
         */
        fun blockSizeFor(sampleRate: Int, frameDurationMs: Float): Int {
            val desired = (frameDurationMs * sampleRate / MILLIS_PER_SECOND).toInt()
            if (desired <= MIN_BLOCK_SIZE) return MIN_BLOCK_SIZE
            val powerOfTwo = if (desired and (desired - 1) == 0) desired else Integer.highestOneBit(desired) shl 1
            return powerOfTwo.coerceAtMost(MAX_BLOCK_SIZE)
        }

        fun create(sampleRate: Int, blockSize: Int, maxBands: Int): BandLayout {
            require(sampleRate > 0) { "sample rate must be positive" }
            require(blockSize in MIN_BLOCK_SIZE..MAX_BLOCK_SIZE && blockSize and (blockSize - 1) == 0) {
                "block size must be a power of two in $MIN_BLOCK_SIZE..$MAX_BLOCK_SIZE"
            }
            require(maxBands >= 2) { "need at least two bands" }
            var best = partition(sampleRate, blockSize, maxBands)
            // Bass divisions collapse onto the same bin, so ask for more divisions until the
            // budget of bands is used up.
            for (divisions in maxBands + 1..maxBands * MAX_DIVISION_FACTOR) {
                val candidate = partition(sampleRate, blockSize, divisions)
                if (candidate.size > maxBands) break
                best = candidate
            }
            return BandLayout(sampleRate, blockSize, best)
        }

        private fun partition(sampleRate: Int, blockSize: Int, divisions: Int): IntArray {
            val nyquistBin = blockSize / 2
            val ratio = MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ
            val lastBins = ArrayList<Int>(divisions)
            var previous = 0
            for (division in 1 until divisions) {
                val edgeHz = MIN_FREQUENCY_HZ * ratio.pow(division.toDouble() / divisions)
                val bin = (edgeHz * blockSize / sampleRate).roundToInt()
                if (bin > previous && bin < nyquistBin) {
                    lastBins.add(bin)
                    previous = bin
                }
            }
            lastBins.add(nyquistBin)
            return lastBins.toIntArray()
        }

        private const val MILLIS_PER_SECOND = 1000f
    }
}
