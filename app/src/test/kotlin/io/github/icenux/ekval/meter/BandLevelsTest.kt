package io.github.icenux.ekval.meter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BandLevelsTest {
    private val rate = 48_000.0
    private val size = 1024
    private val bands = listOf(125.0, 1_000.0, 8_000.0)

    /** A spectrum with [magnitude] in the bin nearest [hz] and nothing elsewhere. */
    private fun tone(hz: Double, magnitude: Int): ByteArray = ByteArray(size).also {
        val bin = Math.round(hz / (rate / size)).toInt()
        it[2 * bin] = magnitude.toByte()
    }

    @Test
    fun aFullScaleToneReadsZeroDecibelsInItsBandOnly() {
        val levels = bandLevelsDb(tone(1_000.0, 127), rate, bands)
        assertEquals(0f, levels[1], 0.1f)
        assertEquals(METER_FLOOR_DB, levels[0])
        assertEquals(METER_FLOOR_DB, levels[2])
    }

    @Test
    fun halfTheAmplitudeIsSixDecibelsLower() {
        val levels = bandLevelsDb(tone(8_000.0, 64), rate, bands)
        assertEquals(-6f, levels[2], 0.1f)
    }

    @Test
    fun aBandNarrowerThanABinStillReads() {
        val narrow = listOf(31.5, 40.0, 50.0)
        val levels = bandLevelsDb(tone(40.0, 127), rate, narrow)
        assertTrue(levels[1] > -1f)
    }

    @Test
    fun levelsRiseAtOnceAndFallSlowly() {
        val meter = Ballistics(fallDbPerSecond = 24f, holdMs = 1_000L)
        meter.update(floatArrayOf(-48f), 0L)
        assertEquals(-6f, meter.update(floatArrayOf(-6f), 100L).levelsDb[0], 0.01f)
        val later = meter.update(floatArrayOf(-48f), 600L)
        assertEquals(-18f, later.levelsDb[0], 0.01f)
        assertEquals(-6f, later.peaksDb[0], 0.01f)
    }

    @Test
    fun aPeakFallsOnlyAfterItsHold() {
        val meter = Ballistics(fallDbPerSecond = 24f, holdMs = 1_000L)
        meter.update(floatArrayOf(-6f), 0L)
        assertEquals(-6f, meter.update(floatArrayOf(-48f), 900L).peaksDb[0], 0.01f)
        assertTrue(meter.update(floatArrayOf(-48f), 1_500L).peaksDb[0] < -6f)
    }
}
