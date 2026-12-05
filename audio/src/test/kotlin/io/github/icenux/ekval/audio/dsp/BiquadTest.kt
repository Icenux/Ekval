package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BiquadTest {
    @Test
    fun peakingFilterHasItsGainAtTheCentreAndNoneFarAway() {
        val curve = parametricCurve(listOf(ParametricFilter(FilterType.PEAKING, 1000.0, 6.0, 1.41)))
        assertEquals(6.0, curve.gainDb(1000.0), 1e-6)
        assertEquals(0.0, curve.gainDb(20.0), 0.05)
        assertEquals(0.0, curve.gainDb(20_000.0), 0.05)
    }

    @Test
    fun lowShelfLiftsTheBassOnly() {
        val curve = parametricCurve(listOf(ParametricFilter(FilterType.LOW_SHELF, 105.0, 6.5, 0.7)))
        assertEquals(6.5, curve.gainDb(20.0), 0.2)
        assertEquals(3.25, curve.gainDb(105.0), 0.05)
        assertEquals(0.0, curve.gainDb(5000.0), 0.02)
    }

    @Test
    fun highShelfCutsTheTrebleOnly() {
        val curve = parametricCurve(listOf(ParametricFilter(FilterType.HIGH_SHELF, 10_000.0, -3.1, 0.7)))
        assertEquals(0.0, curve.gainDb(100.0), 0.01)
        assertEquals(-1.55, curve.gainDb(10_000.0), 0.05)
        assertTrue(curve.gainDb(20_000.0) < -2.8)
    }

    @Test
    fun filtersAddUpInDecibels() {
        val a = ParametricFilter(FilterType.PEAKING, 500.0, 3.0, 1.0)
        val b = ParametricFilter(FilterType.PEAKING, 2000.0, -4.0, 2.0)
        val both = parametricCurve(listOf(a, b))
        val separately = parametricCurve(listOf(a)) + parametricCurve(listOf(b))
        for (frequency in listOf(50.0, 500.0, 1000.0, 2000.0, 8000.0)) {
            assertEquals(separately.gainDb(frequency), both.gainDb(frequency), 1e-9)
        }
    }

    @Test
    fun invalidFiltersAreIgnored() {
        val curve = parametricCurve(listOf(ParametricFilter(FilterType.PEAKING, 0.0, 6.0, 1.0)))
        assertEquals(0.0, curve.gainDb(1000.0), 0.0)
    }
}
