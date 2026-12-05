package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.EqNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeCurveTest {
    private val grid = (0..400).map { 20.0 * Math.pow(1000.0, it / 400.0) }

    @Test
    fun noNodesIsFlat() {
        val curve = nodeCurve(emptyList())
        grid.forEach { assertEquals(0.0, curve.gainDb(it), 0.0) }
    }

    @Test
    fun curvePassesThroughEveryNode() {
        val nodes = listOf(EqNode(80.0, 3.5), EqNode(700.0, -2.0), EqNode(5000.0, 6.0))
        val curve = nodeCurve(nodes)
        nodes.forEach { assertEquals(it.gainDb, curve.gainDb(it.frequencyHz), 1e-9) }
    }

    @Test
    fun curveReturnsToZeroAtTheEdges() {
        val curve = nodeCurve(listOf(EqNode(1000.0, 6.0)))
        assertEquals(0.0, curve.gainDb(20.0), 1e-9)
        assertEquals(0.0, curve.gainDb(20_000.0), 1e-9)
        assertEquals(0.0, curve.gainDb(5.0), 1e-9)
        assertEquals(0.0, curve.gainDb(30_000.0), 1e-9)
    }

    @Test
    fun nodeOnTheEdgeReplacesTheAnchor() {
        val curve = nodeCurve(listOf(EqNode(20.0, 4.0), EqNode(20_000.0, -3.0)))
        assertEquals(4.0, curve.gainDb(20.0), 1e-9)
        assertEquals(-3.0, curve.gainDb(20_000.0), 1e-9)
    }

    @Test
    fun curveNeverOvershootsItsNodes() {
        val curve =
            nodeCurve(listOf(EqNode(60.0, 12.0), EqNode(70.0, -12.0), EqNode(4000.0, 12.0), EqNode(4100.0, 0.0)))
        grid.forEach {
            val gain = curve.gainDb(it)
            assertTrue("gain $gain at $it Hz", gain <= 12.0 + 1e-9 && gain >= -12.0 - 1e-9)
        }
    }

    @Test
    fun curveIsMonotoneBetweenNeighbours() {
        val curve = nodeCurve(listOf(EqNode(100.0, 0.0), EqNode(1000.0, 6.0)))
        val between = grid.filter { it in 100.0..1000.0 }.map { curve.gainDb(it) }
        between.zipWithNext().forEach { (a, b) -> assertTrue(b >= a - 1e-9) }
    }

    @Test
    fun orderOfNodesDoesNotMatter() {
        val nodes = listOf(EqNode(5000.0, 6.0), EqNode(80.0, 3.0), EqNode(700.0, -2.0))
        val a = nodeCurve(nodes)
        val b = nodeCurve(nodes.sortedBy { it.frequencyHz })
        grid.forEach { assertEquals(b.gainDb(it), a.gainDb(it), 1e-12) }
    }

    @Test
    fun laterNodeWinsAtTheSameFrequency() {
        val curve = nodeCurve(listOf(EqNode(1000.0, 2.0), EqNode(1000.0, 5.0)))
        assertEquals(5.0, curve.gainDb(1000.0), 1e-9)
    }

    @Test
    fun outOfRangeNodesAreClampedToTheEdges() {
        val curve = nodeCurve(listOf(EqNode(5.0, 3.0), EqNode(40_000.0, -3.0)))
        assertEquals(3.0, curve.gainDb(20.0), 1e-9)
        assertEquals(-3.0, curve.gainDb(20_000.0), 1e-9)
    }

    @Test
    fun graphicCurveIsLinearOnLogAxisAndConstantOutside() {
        val curve = graphicCurve(listOf(EqNode(100.0, 0.0), EqNode(10_000.0, 10.0)))
        assertEquals(5.0, curve.gainDb(1000.0), 1e-9)
        assertEquals(0.0, curve.gainDb(20.0), 1e-9)
        assertEquals(10.0, curve.gainDb(20_000.0), 1e-9)
        assertEquals(0.0, graphicCurve(emptyList()).gainDb(1000.0), 0.0)
    }
}
