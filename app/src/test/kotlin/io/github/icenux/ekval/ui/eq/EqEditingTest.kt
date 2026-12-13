package io.github.icenux.ekval.ui.eq

import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.PostEq
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class EqEditingTest {
    private val low = EqNode(100.0, 3.0)
    private val mid = EqNode(1_000.0, -2.0)
    private val high = EqNode(8_000.0, 4.0)

    @Test
    fun frequencyAxisIsLogarithmicAndReversible() {
        assertEquals(0f, frequencyToFraction(20.0), 1e-6f)
        assertEquals(1f, frequencyToFraction(20_000.0), 1e-6f)
        assertEquals(0.5f, frequencyToFraction(Math.sqrt(20.0 * 20_000.0)), 1e-6f)
        for (hz in listOf(20.0, 63.0, 440.0, 2_400.0, 20_000.0)) {
            assertEquals(hz, fractionToFrequency(frequencyToFraction(hz)), hz * 1e-5)
        }
        assertEquals(20.0, fractionToFrequency(-1f), 0.0)
        assertEquals(20_000.0, fractionToFrequency(2f), 1e-9)
    }

    @Test
    fun valuesAreRoundedToUsefulSteps() {
        assertEquals(2_430.0, EqLimits.roundFrequency(2_434.7), 1e-9)
        assertEquals(98.7, EqLimits.roundFrequency(98.66), 1e-9)
        assertEquals(20.0, EqLimits.roundFrequency(3.0), 0.0)
        assertEquals(20_000.0, EqLimits.roundFrequency(25_000.0), 0.0)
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
        val linked = PostEq(linked = true, left = listOf(low))
        assertEquals(listOf(mid), linked.withNodes(Channel.RIGHT, listOf(mid)).left)

        val split = linked.unlinked()
        assertEquals(listOf(low), split.nodesFor(Channel.RIGHT))
        val edited = split.withNodes(Channel.RIGHT, listOf(high))
        assertEquals(listOf(low), edited.nodesFor(Channel.LEFT))
        assertEquals(listOf(high), edited.nodesFor(Channel.RIGHT))

        val joined = edited.relinked()
        assertEquals(listOf(low), joined.nodesFor(Channel.RIGHT))
    }
}
