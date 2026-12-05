package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BandLayoutTest {
    @Test
    fun blockSizeFollowsThePlatformRule() {
        assertEquals(512, BandLayout.blockSizeFor(48_000, 10f))
        assertEquals(2048, BandLayout.blockSizeFor(48_000, 40f))
        assertEquals(2048, BandLayout.blockSizeFor(44_100, 40f))
        assertEquals(4096, BandLayout.blockSizeFor(96_000, 40f))
        assertEquals(4096, BandLayout.blockSizeFor(48_000, 80f))
        assertEquals(8, BandLayout.blockSizeFor(48_000, 0f))
        assertEquals(16_384, BandLayout.blockSizeFor(48_000, 700f))
    }

    @Test
    fun layoutUsesTheBudgetOfBandsButNeverExceedsIt() {
        for (block in listOf(512, 2048, 4096, 8192)) {
            for (max in listOf(16, 64, 96, 128)) {
                val layout = BandLayout.create(48_000, block, max)
                assertTrue("block $block max $max got ${layout.bandCount}", layout.bandCount <= max)
                assertTrue(
                    "block $block max $max got ${layout.bandCount}",
                    layout.bandCount >= minOf(max, block / 2) * 3 / 4
                )
            }
        }
    }

    /** Mirrors the effect: a band ends at the bin `int(0.5 + cutoff * block / rate)`. */
    @Test
    fun cutoffsMapToStrictlyIncreasingBinsEndingAtNyquist() {
        val layout = BandLayout.create(48_000, 2048, 96)
        var previous = -1
        for (band in 0 until layout.bandCount) {
            val bin = (0.5f + layout.cutoffHz(band) * 2048 / 48_000).toInt()
            assertTrue("band $band bin $bin after $previous", bin > previous)
            previous = bin
        }
        assertEquals(1024, previous)
    }

    @Test
    fun everyFrequencyBelongsToTheBandWhoseBinsContainIt() {
        val layout = BandLayout.create(48_000, 2048, 96)
        val binWidth = 48_000.0 / 2048
        var firstBin = 0
        for (band in 0 until layout.bandCount) {
            val lastBin = (0.5f + layout.cutoffHz(band) * 2048 / 48_000).toInt()
            assertEquals(band, layout.bandAt(firstBin * binWidth))
            assertEquals(band, layout.bandAt(lastBin * binWidth))
            val centre = layout.centerHz(band)
            assertTrue(centre >= firstBin.coerceAtLeast(1) * binWidth - 1e-6)
            assertTrue(centre <= maxOf(lastBin * binWidth, binWidth) + 1e-6)
            firstBin = lastBin + 1
        }
    }

    @Test
    fun bassGetsOneBandPerBin() {
        val layout = BandLayout.create(48_000, 2048, 96)
        val binWidth = 48_000.0 / 2048
        for (bin in 2..8) {
            assertTrue(layout.bandAt(bin * binWidth) != layout.bandAt((bin + 1) * binWidth))
        }
    }

    @Test
    fun aSmoothCurveIsFollowedClosely() {
        val target = nodeCurve(listOf(EqNode(80.0, 4.0), EqNode(700.0, -1.0), EqNode(5000.0, 6.0)))
        val layout = BandLayout.create(48_000, 4096, 96)
        val result = deviation(target, layout.realized(layout.sample(target)))
        assertTrue("max ${result.maxDb}", result.maxDb < 0.8)
        assertTrue("mean ${result.meanDb}", result.meanDb < 0.15)
    }

    @Test
    fun aRealHeadphoneCorrectionIsFollowedWithinTheMeasuredBounds() {
        // Sennheiser HD 600, AutoEq ParametricEQ (oratory1990).
        val filters = listOf(
            ParametricFilter(FilterType.LOW_SHELF, 105.0, 6.5, 0.70),
            ParametricFilter(FilterType.PEAKING, 125.0, -2.7, 0.55),
            ParametricFilter(FilterType.PEAKING, 8445.0, 3.3, 1.61),
            ParametricFilter(FilterType.PEAKING, 522.0, 0.7, 1.02),
            ParametricFilter(FilterType.PEAKING, 1298.0, -1.2, 2.14),
            ParametricFilter(FilterType.HIGH_SHELF, 10_000.0, -3.1, 0.70),
            ParametricFilter(FilterType.PEAKING, 3158.0, -1.8, 3.67),
            ParametricFilter(FilterType.PEAKING, 2166.0, 0.9, 3.32),
            ParametricFilter(FilterType.PEAKING, 6639.0, 2.2, 5.82),
            ParametricFilter(FilterType.PEAKING, 5433.0, -1.2, 5.70)
        )
        val target = parametricCurve(filters)
        val coarse = BandLayout.create(48_000, 2048, 96)
        val fine = BandLayout.create(48_000, 8192, 96)
        val coarseDeviation = deviation(target, coarse.realized(coarse.sample(target)))
        val fineDeviation = deviation(target, fine.realized(fine.sample(target)))
        assertTrue("coarse max ${coarseDeviation.maxDb}", coarseDeviation.maxDb < 2.5)
        assertTrue("coarse mean ${coarseDeviation.meanDb}", coarseDeviation.meanDb < 0.3)
        assertTrue("fine max ${fineDeviation.maxDb}", fineDeviation.maxDb < 1.0)
        assertTrue(fineDeviation.meanDb < coarseDeviation.meanDb)
    }

    @Test
    fun invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { BandLayout.create(48_000, 1000, 64) }
        assertThrows(IllegalArgumentException::class.java) { BandLayout.create(0, 1024, 64) }
        assertThrows(IllegalArgumentException::class.java) { BandLayout.create(48_000, 1024, 1) }
        val layout = BandLayout.create(48_000, 1024, 16)
        assertThrows(IllegalArgumentException::class.java) { layout.realized(DoubleArray(3)) }
    }
}
