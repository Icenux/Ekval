package io.github.icenux.ekval.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DecibelsTest {
    @Test
    fun zeroDecibelsIsUnityGain() {
        assertEquals(1.0, decibelsToLinear(0.0), 1e-12)
    }

    @Test
    fun twentyDecibelsIsTenfold() {
        assertEquals(10.0, decibelsToLinear(20.0), 1e-12)
        assertEquals(20.0, linearToDecibels(10.0), 1e-12)
    }

    @Test
    fun conversionRoundTrips() {
        for (db in listOf(-24.0, -6.2, 0.0, 3.5, 12.0)) {
            assertEquals(db, linearToDecibels(decibelsToLinear(db)), 1e-9)
        }
    }

    @Test
    fun nonPositiveLinearGainIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { linearToDecibels(0.0) }
    }
}
