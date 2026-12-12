package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectionPreviewTest {
    private val spec = EngineSpec(sampleRate = 48_000, frameDurationMs = 40f)

    /** A strong over-ear correction: a big bass shelf, a dip and a treble peak. */
    private val parametric = CorrectionSource.Parametric(
        listOf(
            ParametricFilter(FilterType.LOW_SHELF, 105.0, 6.5, 0.7),
            ParametricFilter(FilterType.PEAKING, 186.0, -3.4, 0.47),
            ParametricFilter(FilterType.PEAKING, 2611.0, 3.9, 1.85),
            ParametricFilter(FilterType.HIGH_SHELF, 10_000.0, -2.1, 0.7)
        )
    )

    private val graphic = CorrectionSource.Graphic(
        listOf(
            EqNode(20.0, 6.0),
            EqNode(100.0, 5.0),
            EqNode(300.0, -1.0),
            EqNode(3_000.0, 3.0),
            EqNode(10_000.0, -2.0),
            EqNode(20_000.0, -2.0)
        )
    )

    @Test
    fun bothFormatsArePlayedCloseToTheFile() {
        for (source in listOf(parametric, graphic)) {
            val preview = previewCorrection(source, spec)
            // The steps of the bass bands cause the largest difference; above them it is small.
            assertTrue("max ${preview.deviation.maxDb}", preview.deviation.maxDb < 3.0)
            assertTrue("mean ${preview.deviation.meanDb}", preview.deviation.meanDb < 0.4)
            assertTrue(preview.bandCount > 16)
        }
    }

    @Test
    fun longerBlocksFollowTheFileMoreClosely() {
        val coarse = previewCorrection(parametric, EngineSpec(sampleRate = 48_000, frameDurationMs = 20f))
        val fine = previewCorrection(parametric, EngineSpec(sampleRate = 48_000, frameDurationMs = 160f))
        assertTrue(fine.deviation.maxDb < coarse.deviation.maxDb)
    }
}
