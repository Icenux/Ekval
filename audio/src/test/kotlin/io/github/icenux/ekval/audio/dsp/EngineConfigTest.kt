package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.Attenuator
import io.github.icenux.ekval.data.model.Correction
import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.Limiter
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Profile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineConfigTest {
    private val spec = EngineSpec(sampleRate = 48_000, frameDurationMs = 40f)

    @Test
    fun emptyProfileIsFlatAndUnattenuated() {
        val config = composeEngineConfig(Profile(), spec)
        assertEquals(spec.layout.bandCount, config.bandCount)
        assertArrayEquals(floatArrayOf(0f, 0f), config.inputGainDb, 0f)
        config.preEqDb.forEach { channel -> channel.forEach { assertEquals(0f, it, 0f) } }
        config.postEqDb.forEach { channel -> channel.forEach { assertEquals(0f, it, 0f) } }
        assertTrue(config.limiter.enabled)
    }

    @Test
    fun automaticHeadroomEqualsTheHighestCombinedGain() {
        val profile = Profile(
            correction = Correction("x", CorrectionSource.Graphic(listOf(EqNode(20.0, 2.0), EqNode(20_000.0, 2.0)))),
            postEq = PostEq(left = listOf(EqNode(1000.0, 4.2)))
        )
        val config = composeEngineConfig(profile, spec)
        val peak = config.postEqDb[0].indices.maxOf { config.preEqDb[0][it] + config.postEqDb[0][it] }
        assertEquals(6.2, peak.toDouble(), 0.05)
        assertEquals(-peak.toDouble(), config.attenuationDb, 1e-4)
        assertEquals(-peak, config.inputGainDb[0], 1e-4f)
        assertEquals(-peak, config.inputGainDb[1], 1e-4f)
    }

    @Test
    fun cutsAloneNeedNoHeadroom() {
        val config = composeEngineConfig(Profile(postEq = PostEq(left = listOf(EqNode(1000.0, -6.0)))), spec)
        assertEquals(0.0, config.attenuationDb, 0.0)
    }

    @Test
    fun manualAttenuationReplacesTheAutomaticOneAndIsNeverPositive() {
        val boosted = PostEq(left = listOf(EqNode(1000.0, 6.0)))
        val manual = composeEngineConfig(Profile(postEq = boosted, attenuator = Attenuator(false, -4.2)), spec)
        assertEquals(-4.2, manual.attenuationDb, 1e-9)
        val positive = composeEngineConfig(Profile(postEq = boosted, attenuator = Attenuator(false, 3.0)), spec)
        assertEquals(0.0, positive.attenuationDb, 0.0)
    }

    @Test
    fun unlinkedChannelsGetTheirOwnCurveAndShareTheHeadroom() {
        val profile = Profile(
            postEq = PostEq(linked = false, left = listOf(EqNode(1000.0, 3.0)), right = listOf(EqNode(1000.0, 8.0)))
        )
        val config = composeEngineConfig(profile, spec)
        assertEquals(3.0, config.postEqDb[0].max().toDouble(), 0.05)
        assertEquals(8.0, config.postEqDb[1].max().toDouble(), 0.05)
        assertEquals(-8.0, config.attenuationDb, 0.05)
        assertEquals(config.inputGainDb[0], config.inputGainDb[1], 0f)
    }

    @Test
    fun linkedChannelsIgnoreTheRightCurve() {
        val profile = Profile(postEq = PostEq(left = listOf(EqNode(1000.0, 3.0)), right = listOf(EqNode(1000.0, 8.0))))
        val config = composeEngineConfig(profile, spec)
        assertArrayEquals(config.postEqDb[0], config.postEqDb[1], 0f)
    }

    @Test
    fun balanceOnlyReducesTheFarSide() {
        assertArrayEquals(doubleArrayOf(0.0, 0.0), balanceDb(0.0), 0.0)
        val right = balanceDb(0.5)
        assertEquals(-6.02, right[0], 0.01)
        assertEquals(0.0, right[1], 0.0)
        val left = balanceDb(-0.5)
        assertEquals(0.0, left[0], 0.0)
        assertEquals(-6.02, left[1], 0.01)
        assertEquals(MUTE_DB, balanceDb(1.0)[0], 0.0)
        assertEquals(MUTE_DB, balanceDb(-7.0)[1], 0.0)
    }

    @Test
    fun balanceAddsToTheAttenuation() {
        val profile = Profile(postEq = PostEq(left = listOf(EqNode(1000.0, 6.0))), balance = 0.5)
        val config = composeEngineConfig(profile, spec)
        assertEquals(config.attenuationDb - 6.02, config.inputGainDb[0].toDouble(), 0.01)
        assertEquals(config.attenuationDb, config.inputGainDb[1].toDouble(), 1e-4)
    }

    @Test
    fun disabledCorrectionIsNotApplied() {
        val source = CorrectionSource.Graphic(listOf(EqNode(20.0, 5.0), EqNode(20_000.0, 5.0)))
        val config = composeEngineConfig(Profile(correction = Correction("x", source, enabled = false)), spec)
        config.preEqDb[0].forEach { assertEquals(0f, it, 0f) }
    }

    @Test
    fun effectCurvesShareThePostEqAndCountTowardsHeadroom() {
        val config = composeEngineConfig(Profile(), spec, extraPostEq = { 3.0 })
        config.postEqDb[0].forEach { assertEquals(3f, it, 0f) }
        assertEquals(-3.0, config.attenuationDb, 1e-9)
    }

    @Test
    fun switchedOffEngineIsTransparentButKeepsItsShape() {
        val profile = Profile(postEq = PostEq(left = listOf(EqNode(1000.0, 6.0))), balance = 1.0)
        val on = composeEngineConfig(profile, spec)
        val off = composeEngineConfig(profile, spec, enabled = false)
        assertEquals(on.bandCount, off.bandCount)
        assertArrayEquals(on.cutoffsHz, off.cutoffsHz, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f), off.inputGainDb, 0f)
        off.postEqDb.forEach { channel -> channel.forEach { assertEquals(0f, it, 0f) } }
        assertFalse(off.limiter.enabled)
    }

    @Test
    fun limiterSettingsAreCarriedOver() {
        val config = composeEngineConfig(Profile(limiter = Limiter(false, -3.0, 2.0, 80.0)), spec)
        assertFalse(config.limiter.enabled)
        assertEquals(-3f, config.limiter.thresholdDb, 0f)
        assertEquals(2f, config.limiter.attackMs, 0f)
        assertEquals(80f, config.limiter.releaseMs, 0f)
    }
}
