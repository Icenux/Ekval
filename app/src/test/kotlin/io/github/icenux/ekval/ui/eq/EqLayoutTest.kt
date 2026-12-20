package io.github.icenux.ekval.ui.eq

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqLayoutTest {
    private fun columns(page: Int, bands: Int) = bandColumnsOnPage(page.dp, bands)

    private fun assertWidth(expected: Double, actual: Dp) = assertEquals(expected, actual.value.toDouble(), 0.01)

    @Test
    fun aPhoneLeavesTheBandsThePageLessMarginsCardPaddingAndScale() {
        // 12 + 12 margins, 8 + 4 inside the card, 42 for the scale.
        assertWidth(282.0, EqMetrics.of(360.dp).bandArea(360.dp))
        assertWidth(315.0, EqMetrics.of(393.dp).bandArea(393.dp))
        // A tablet keeps 16 + 16 margins, 16 + 8 inside the card and 52 for the scale.
        assertWidth(958.0, EqMetrics.of(1066.dp).bandArea(1066.dp))
    }

    @Test
    fun fiveAndTenBandsFitEveryPhone() {
        for (page in listOf(360, 393, 411)) {
            for (bands in listOf(5, 10)) assertFalse("$bands bands at $page dp", columns(page, bands).scrolls)
        }
        assertWidth(56.4, columns(360, 5).width)
        assertWidth(28.2, columns(360, 10).width)
        assertWidth(31.5, columns(393, 10).width)
        assertWidth(33.3, columns(411, 10).width)
    }

    @Test
    fun fifteenAndThirtyOneBandsScrollOnAPhoneInColumnsOfThirty() {
        for (page in listOf(360, 393, 411)) {
            for (bands in listOf(15, 31)) {
                val columns = columns(page, bands)
                assertTrue("$bands bands at $page dp", columns.scrolls)
                assertWidth(30.0, columns.width)
            }
        }
    }

    @Test
    fun aTabletKeepsItsColumns() {
        assertWidth(98.4, columns(600, 5).width)
        assertWidth(49.2, columns(600, 10).width)
        assertWidth(32.8, columns(600, 15).width)
        assertFalse(columns(600, 15).scrolls)
        assertTrue(columns(600, 31).scrolls)
        assertWidth(30.0, columns(600, 31).width)
        for (bands in listOf(5, 10, 15, 31)) assertFalse("$bands bands at 1066 dp", columns(1066, bands).scrolls)
        assertWidth(191.6, columns(1066, 5).width)
        assertWidth(30.9, columns(1066, 31).width)
    }

    @Test
    fun aPhoneScaleLeavesOutTheDecimal() {
        val locale = java.util.Locale.forLanguageTag("cs")
        assertEquals("+12 dB", scaleLabel(12.0, locale, whole = true))
        assertEquals("\u22126 dB", scaleLabel(-6.0, locale, whole = true))
        assertEquals("0 dB", scaleLabel(0.0, locale, whole = true))
        assertEquals("+12,0 dB", scaleLabel(12.0, locale, whole = false))
    }

    @Test
    fun columnsAreNeverNarrowerThanTheirMinimum() {
        assertEquals(BandColumns(30.dp, scrolls = true), bandColumns(100.dp, 4, 30.dp))
        assertEquals(BandColumns(25.dp, scrolls = false), bandColumns(100.dp, 4, 25.dp))
    }
}
