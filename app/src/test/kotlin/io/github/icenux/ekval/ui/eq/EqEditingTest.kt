package io.github.icenux.ekval.ui.eq

import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.PostEq
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
    fun addingKeepsNodesSortedAndSelectsTheNewOne() {
        val edit = addNode(listOf(low, high), mid)!!
        assertEquals(listOf(low, mid, high), edit.nodes)
        assertEquals(1, edit.selected)
    }

    @Test
    fun addingStopsAtTheLimit() {
        val full = List(EqLimits.MAX_NODES) { EqNode(100.0 + it, 0.0) }
        assertNull(addNode(full, mid))
    }

    @Test
    fun movingFollowsTheNodeToItsNewPlace() {
        val moved = EqNode(10_000.0, 1.0)
        val edit = moveNode(listOf(low, mid, high), 0, moved)
        assertEquals(listOf(mid, high, moved), edit.nodes)
        assertEquals(2, edit.selected)
        assertSame(moved, edit.nodes[edit.selected])
    }

    @Test
    fun movingOntoAnEqualNodeKeepsTheMovedOneSelected() {
        val twin = mid.copy()
        val edit = moveNode(listOf(low, mid, high), 2, twin)
        assertSame(twin, edit.nodes[edit.selected])
    }

    @Test
    fun removingSelectsANeighbour() {
        assertEquals(NodeEdit(listOf(low, mid), 1), removeNode(listOf(low, mid, high), 2))
        assertEquals(NodeEdit(listOf(mid, high), 0), removeNode(listOf(low, mid, high), 0))
        assertEquals(NodeEdit(emptyList(), -1), removeNode(listOf(low), 0))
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
