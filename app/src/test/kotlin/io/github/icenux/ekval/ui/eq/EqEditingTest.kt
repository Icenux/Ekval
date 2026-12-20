package io.github.icenux.ekval.ui.eq

import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.PostEq
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class EqEditingTest {
    @Test
    fun valuesAreRoundedToUsefulSteps() {
        assertEquals(3.5, EqLimits.roundGain(3.46), 1e-9)
        assertEquals(12.0, EqLimits.roundGain(40.0), 0.0)
        assertEquals(-12.0, EqLimits.roundGain(-40.0), 0.0)
    }

    @Test
    fun slidersMapTheirHeightToTheGainRange() {
        assertEquals(12.0, gainAtY(0f, 200f), 0.0)
        assertEquals(0.0, gainAtY(100f, 200f), 0.0)
        assertEquals(-12.0, gainAtY(200f, 200f), 0.0)
        assertEquals(6.0, gainAtY(yOfGain(6.0, 200f), 200f), 0.05)
        assertEquals(100f, yOfGain(0.0, 200f), 1e-3f)
        assertEquals(true, yOfGain(12.0, 200f) < yOfGain(-12.0, 200f))
    }

    @Test
    fun typedGainsAcceptCommaPointAndTypographicMinus() {
        assertEquals(-3.5, parseGain("−3,5")!!, 0.0)
        assertEquals(2.3, parseGain(" 2.25 ")!!, 0.0)
        assertEquals(null, parseGain("13"))
        assertEquals(null, parseGain("abc"))
    }

    @Test
    fun bandsAreLabelledLikeOnAGraphicEqualiser() {
        val labels = listOf(31.5, 250.0, 1_000.0, 1_250.0, 12_500.0).map { bandLabel(it, Locale.US) }
        assertEquals(listOf("31.5", "250", "1k", "1.25k", "12.5k"), labels)
        assertEquals("31,5", bandLabel(31.5, Locale.forLanguageTag("cs")))
        assertEquals("1.25 kHz", bandName(1_250.0, Locale.US))
        assertEquals("63 Hz", bandName(63.0, Locale.US))
    }

    @Test
    fun linkedChannelsShareTheLeftCurve() {
        val linked = PostEq(linked = true).withBandGain(Channel.LEFT, 2, 3.0)
        assertEquals(-2.0, linked.withBandGain(Channel.RIGHT, 5, -2.0).gainsFor(Channel.LEFT)[5], 1e-9)

        val split = linked.unlinked()
        assertEquals(3.0, split.gainsFor(Channel.RIGHT)[2], 1e-9)
        val edited = split.withBandGain(Channel.RIGHT, 7, 4.0)
        assertEquals(0.0, edited.gainsFor(Channel.LEFT)[7], 1e-9)
        assertEquals(4.0, edited.gainsFor(Channel.RIGHT)[7], 1e-9)

        val joined = edited.relinked()
        assertEquals(linked.gainsFor(Channel.LEFT), joined.gainsFor(Channel.RIGHT))
    }
}
