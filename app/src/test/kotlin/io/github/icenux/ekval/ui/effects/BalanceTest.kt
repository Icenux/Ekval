package io.github.icenux.ekval.ui.effects

import org.junit.Assert.assertEquals
import org.junit.Test

class BalanceTest {
    @Test
    fun theCentreKeepsBothSidesFull() {
        assertEquals(100, Balance.leftPercent(0.0))
        assertEquals(100, Balance.rightPercent(0.0))
        assertEquals("0", Balance.shortText(0.0, "L", "R"))
    }

    @Test
    fun movingRightLowersOnlyTheLeftSide() {
        assertEquals(70, Balance.leftPercent(0.3))
        assertEquals(100, Balance.rightPercent(0.3))
        assertEquals("R 30", Balance.shortText(0.3, "L", "R"))
    }

    @Test
    fun theFarLeftMutesTheRightSide() {
        assertEquals(100, Balance.leftPercent(-1.0))
        assertEquals(0, Balance.rightPercent(-1.0))
        assertEquals("L 100", Balance.shortText(-1.0, "L", "R"))
    }

    @Test
    fun positionsAreRoundedToWholePercentsAndClamped() {
        assertEquals(0.12, Balance.round(0.1234), 1e-9)
        assertEquals(1.0, Balance.round(1.7), 1e-9)
    }
}
