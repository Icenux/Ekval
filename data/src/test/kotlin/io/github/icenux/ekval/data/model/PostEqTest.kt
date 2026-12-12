package io.github.icenux.ekval.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PostEqTest {
    @Test
    fun theBandSetsAreTheStandardOnes() {
        assertEquals(listOf(5, 10, 15, 31), BandSet.entries.map { it.count })
        assertEquals(1_000.0, BandSet.TEN.frequencies[5], 0.0)
        assertEquals(20.0, BandSet.THIRTY_ONE.frequencies.first(), 0.0)
        assertEquals(20_000.0, BandSet.THIRTY_ONE.frequencies.last(), 0.0)
        for (set in BandSet.entries) assertEquals(set.frequencies.sorted(), set.frequencies)
    }

    @Test
    fun aFlatEqHasEveryBandAtZero() {
        assertTrue(PostEq().gainsFor(Channel.LEFT).all { it == 0.0 })
        assertEquals(10, PostEq().gainsFor(Channel.LEFT).size)
    }

    @Test
    fun settingABandChangesOnlyThatBand() {
        val eq = PostEq().withBandGain(Channel.LEFT, 5, 4.5)
        val gains = eq.gainsFor(Channel.LEFT)
        assertEquals(4.5, gains[5], 0.0)
        assertEquals(9, gains.count { it == 0.0 })
        assertEquals(BandSet.TEN.frequencies, eq.left.map { it.frequencyHz })
    }

    @Test
    fun anotherBandCountFollowsTheSameCurve() {
        val ten = PostEq().withBandGain(Channel.LEFT, 5, 6.0)
        val thirtyOne = ten.copy(bands = BandSet.THIRTY_ONE).gainsFor(Channel.LEFT)
        assertEquals(6.0, thirtyOne[BandSet.THIRTY_ONE.frequencies.indexOf(1_000.0)], 1e-9)
        // Half way to the next octave band on a logarithmic axis.
        assertEquals(4.0, thirtyOne[BandSet.THIRTY_ONE.frequencies.indexOf(1_250.0)], 0.1)
        // Switching back without editing gives the same bands again.
        assertEquals(
            ten.gainsFor(Channel.LEFT),
            ten.copy(bands = BandSet.FIVE).copy(bands = BandSet.TEN).gainsFor(Channel.LEFT)
        )
    }

    @Test
    fun freePointsFromOlderVersionsAreReadAsBands() {
        val old = PostEq(left = listOf(EqNode(1_000.0, 3.0)))
        val gains = old.gainsFor(Channel.LEFT)
        assertEquals(3.0, gains[5], 1e-9)
        assertTrue(gains.first() in 0.0..3.0)
    }

    @Test
    fun separateChannelsKeepTheirOwnBands() {
        val eq = PostEq(linked = false).withBandGain(Channel.RIGHT, 0, -3.0)
        assertEquals(0.0, eq.gainsFor(Channel.LEFT)[0], 0.0)
        assertEquals(-3.0, eq.gainsFor(Channel.RIGHT)[0], 0.0)
        assertTrue(eq.flattened().gainsFor(Channel.RIGHT).all { it == 0.0 })
    }
}
