package io.github.icenux.ekval.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    private val english = Locale.ENGLISH
    private val czech = Locale.forLanguageTag("cs")

    @Test
    fun frequenciesSwitchToKilohertz() {
        assertEquals("120 Hz", formatFrequency(120.0, english))
        assertEquals("2.4 kHz", formatFrequency(2_430.0, english))
        assertEquals("2,4 kHz", formatFrequency(2_430.0, czech))
    }

    @Test
    fun gainsAreSignedWithATypographicMinus() {
        assertEquals("+3.5 dB", formatDb(3.5, english))
        assertEquals("−4.2 dB", formatDb(-4.2, english))
        assertEquals("0.0 dB", formatDb(-0.04, english))
        assertEquals("−1,0 dB", formatDb(-1.0, czech))
        assertEquals("3.5 dB", formatDb(3.5, english, signed = false))
    }

    @Test
    fun timesKeepADecimalOnlyWhenShort() {
        assertEquals("1.5 ms", formatMs(1.5, english))
        assertEquals("80 ms", formatMs(80.0, english))
    }
}
