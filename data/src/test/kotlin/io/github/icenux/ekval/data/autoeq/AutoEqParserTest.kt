package io.github.icenux.ekval.data.autoeq

import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AutoEqParserTest {
    private val parametric = """
        Preamp: -6.4 dB
        Filter 1: ON LSC Fc 105 Hz Gain 6.5 dB Q 0.70
        Filter 2: ON PK Fc 186 Hz Gain -3.4 dB Q 0.47
        Filter 3: ON PK Fc 2611 Hz Gain 3.9 dB Q 1.85
        Filter 4: OFF PK Fc 5000 Hz Gain 2.0 dB Q 2.00
        Filter 5: ON HSC Fc 10000 Hz Gain -2.1 dB Q 0.70
    """.trimIndent()

    private val graphic = "GraphicEQ: 20 -0.6; 21 -0.6; 22 -0.5; 1000 0.0; 19871 -4.2"

    private fun expect(error: ImportError, text: String) {
        try {
            AutoEqParser.parse(text)
            fail("expected $error")
        } catch (e: ImportException) {
            assertEquals(error, e.error)
        }
    }

    @Test
    fun readsParametricFiltersAndSkipsThePreampAndTurnedOffOnes() {
        val source = AutoEqParser.parse(parametric) as CorrectionSource.Parametric
        assertEquals(4, source.filters.size)
        assertEquals(ParametricFilter(FilterType.LOW_SHELF, 105.0, 6.5, 0.7), source.filters[0])
        assertEquals(FilterType.HIGH_SHELF, source.filters[3].type)
    }

    @Test
    fun readsGraphicPointsInOrder() {
        val source = AutoEqParser.parse(graphic) as CorrectionSource.Graphic
        assertEquals(5, source.points.size)
        assertEquals(19871.0, source.points.last().frequencyHz, 0.0)
        assertEquals(-4.2, source.points.last().gainDb, 0.0)
    }

    @Test
    fun recognisesTheFormatFromTheContentNotTheName() {
        assertTrue(AutoEqParser.parse(Char(0xFEFF) + graphic + "\n") is CorrectionSource.Graphic)
        assertTrue(AutoEqParser.parse("Filter: ON PK Fc 1000 Hz Gain 1 dB Q 1") is CorrectionSource.Parametric)
    }

    @Test
    fun shelvesWithoutQGetTheUsualOne() {
        val source = AutoEqParser.parse("Filter 1: ON LS Fc 100 Hz Gain 3 dB") as CorrectionSource.Parametric
        assertEquals(0.71, source.filters.single().q, 0.0)
    }

    @Test
    fun emptyAndHugeFilesAreRefused() {
        expect(ImportError.EMPTY_OR_TOO_LARGE, "  \n ")
        expect(ImportError.EMPTY_OR_TOO_LARGE, "x".repeat(AutoEqParser.MAX_CHARS + 1))
    }

    @Test
    fun otherTextIsAnUnknownFormat() {
        expect(ImportError.UNKNOWN_FORMAT, "Hello, these are my favourite headphones.")
    }

    @Test
    fun damagedFilesAreRefusedWithABadValue() {
        expect(ImportError.BAD_VALUE, "GraphicEQ: 20 -0.6; 21")
        expect(ImportError.BAD_VALUE, "GraphicEQ: 20 abc; 30 1")
        expect(ImportError.BAD_VALUE, "GraphicEQ: 20 1")
        expect(ImportError.BAD_VALUE, "Filter 1: ON PK Fc 1000 Hz Gain 80 dB Q 1")
        expect(ImportError.BAD_VALUE, "Filter 1: ON PK Fc 1000 Hz Gain 3 dB")
        expect(ImportError.BAD_VALUE, "Filter 1: ON XX Fc 1000 Hz Gain 3 dB Q 1")
        expect(ImportError.BAD_VALUE, "Filter 1: ON PK Gain 3 dB Q 1")
        expect(ImportError.BAD_VALUE, "Filter 1: OFF PK Fc 1000 Hz Gain 3 dB Q 1")
        expect(ImportError.BAD_VALUE, "Filter 1: ON PK Fc NaN Hz Gain 3 dB Q 1")
    }

    @Test
    fun theNameComesFromTheAutoEqFileName() {
        assertEquals("Brand Model", AutoEqParser.nameFromFile("Brand Model ParametricEQ.txt"))
        assertEquals("Brand Model", AutoEqParser.nameFromFile("Brand Model GraphicEQ.txt"))
        assertEquals("my file", AutoEqParser.nameFromFile("my file.txt"))
    }
}
