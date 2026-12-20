package io.github.icenux.ekval.audio.dsp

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
    fun invalidArgumentsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { BandLayout.create(48_000, 1000, 64) }
        assertThrows(IllegalArgumentException::class.java) { BandLayout.create(0, 1024, 64) }
        assertThrows(IllegalArgumentException::class.java) { BandLayout.create(48_000, 1024, 1) }
    }
}
