package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.BassBoost
import io.github.icenux.ekval.data.model.BassTuner
import io.github.icenux.ekval.data.model.BassType
import io.github.icenux.ekval.data.model.Clarity
import io.github.icenux.ekval.data.model.Compressor
import io.github.icenux.ekval.data.model.CompressorBand
import io.github.icenux.ekval.data.model.CompressorPreset
import io.github.icenux.ekval.data.model.DynamicBand
import io.github.icenux.ekval.data.model.DynamicEq
import io.github.icenux.ekval.data.model.Effects
import io.github.icenux.ekval.data.model.EqualLoudness
import io.github.icenux.ekval.data.model.Loudness
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Reverb
import io.github.icenux.ekval.data.model.ReverbRoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EffectsTest {
    private val spec = EngineSpec(sampleRate = 48_000, frameDurationMs = 40f)

    @Test
    fun clarityLiftsOnlyTheTreble() {
        val curve = clarityCurve(Clarity(enabled = true, gainDb = 6.0))
        assertEquals(0.0, curve.gainDb(100.0), 0.1)
        assertEquals(6.0, curve.gainDb(18_000.0), 0.6)
        assertEquals(3.0, curve.gainDb(Clarity.FREQUENCY_HZ), 0.5)
        assertEquals(0.0, clarityCurve(Clarity(enabled = false, gainDb = 6.0)).gainDb(18_000.0), 0.0)
    }

    @Test
    fun effectsCountInTheAutomaticPreamp() {
        val plain = composeEngineConfig(Profile(), spec)
        val bright =
            composeEngineConfig(Profile(effects = Effects(clarity = Clarity(enabled = true, gainDb = 6.0))), spec)
        assertEquals(0.0, plain.attenuationDb, 0.0)
        assertTrue(bright.attenuationDb < -5.0)
    }

    @Test
    fun bassGainGoesBeforeTheCompressorAndPostGainAfter() {
        val bass = BassTuner(enabled = true, cutoffHz = 80.0, gainDb = 6.0, postGainDb = -3.0)
        val config = composeEngineConfig(Profile(effects = Effects(bassTuner = bass)), spec)
        val lowest = 0
        assertEquals(6.0, config.preEqDb[0][lowest].toDouble(), 0.7)
        assertEquals(-3.0, config.postEqDb[0][lowest].toDouble(), 0.7)
        assertEquals(0.0, config.preEqDb[0].last().toDouble(), 0.1)
    }

    @Test
    fun theCompressorIsCreatedOnlyWhenAnEffectNeedsIt() {
        assertTrue(composeEngineConfig(Profile(), spec).mbc.isEmpty())
        val natural = Effects(bassTuner = BassTuner(enabled = true))
        assertTrue(composeMbc(natural).isEmpty())
        val sustain = Effects(bassTuner = BassTuner(enabled = true, type = BassType.SUSTAIN))
        assertEquals(MBC_BANDS, composeMbc(sustain).size)
        assertEquals(MBC_BANDS, composeMbc(Effects(compressor = Compressor(enabled = true))).size)
    }

    @Test
    fun bandsRiseAndCoverTheAudibleRange() {
        val effects = Effects(
            compressor = Compressor(enabled = true),
            dynamicEq = DynamicEq(enabled = true, bands = listOf(DynamicBand(frequencyHz = 3_000.0))),
            bassTuner = BassTuner(enabled = true, type = BassType.TRANSIENT, cutoffHz = 100.0)
        )
        val bands = composeMbc(effects)
        assertEquals(MBC_BANDS, bands.size)
        bands.zipWithNext().forEach { (a, b) -> assertTrue(a.cutoffHz < b.cutoffHz) }
        assertEquals(MAX_FREQUENCY_HZ.toFloat(), bands.last().cutoffHz, 0f)
        // The dynamic band wins at its frequency, the bass compressor below the cutoff.
        val dynamic = dynamicBand(DynamicBand(frequencyHz = 3_000.0))
        assertTrue(bands.any { it.cutoffHz > 3_000f && kotlin.math.abs(it.ratio - dynamic.ratio.toFloat()) < 1e-4f })
        assertEquals(3f, bands.first().ratio, 0f)
    }

    @Test
    fun theDynamicEqOnlyCuts() {
        val band = dynamicBand(DynamicBand(gainDb = -4.0, thresholdDb = -30.0))
        val twelveOver = compressedLevel(band, -18.0)
        assertEquals(-22.0, twelveOver, 0.1)
        assertEquals(1.0, dynamicBand(DynamicBand(gainDb = 3.0)).ratio, 0.0)
    }

    @Test
    fun presetsGetStrongerWithStrength() {
        val soft = presetBand(CompressorPreset.NIGHT, 0)
        val hard = presetBand(CompressorPreset.NIGHT, 100)
        assertTrue(hard.ratio > soft.ratio)
        assertTrue(hard.thresholdDb < soft.thresholdDb)
        assertTrue(hard.makeupDb > 0.0)
    }

    @Test
    fun customUsesTheOwnBands() {
        val own = List(Compressor.BAND_COUNT) { CompressorBand(thresholdDb = -10.0 * (it + 1)) }
        val compressor = Compressor(enabled = true, preset = CompressorPreset.CUSTOM, bands = own)
        assertEquals(own, compressorBands(compressor))
    }

    @Test
    fun levellingTurnsTheLimiterOn() {
        val profile = Profile(
            limiter = io.github.icenux.ekval.data.model.Limiter(enabled = false),
            effects = Effects(compressor = Compressor(enabled = true, preset = CompressorPreset.LEVEL))
        )
        assertTrue(composeEngineConfig(profile, spec).limiter.enabled)
    }

    @Test
    fun equalLoudnessAddsBassWhenQuieter() {
        val loudness = EqualLoudness(enabled = true, referencePercent = 70, thresholdPercent = 10)
        val atReference = equalLoudnessCurve(loudness, Listening(70))
        assertEquals(0.0, atReference.gainDb(40.0), 0.0)
        val quiet = equalLoudnessCurve(loudness, Listening(30))
        assertTrue(quiet.gainDb(40.0) > 3.0)
        assertEquals(0.0, quiet.gainDb(1_000.0), 0.3)
        val quieter = equalLoudnessCurve(loudness, Listening(15))
        assertTrue(quieter.gainDb(40.0) > quiet.gainDb(40.0))
        assertTrue(quieter.gainDb(20.0) <= MAX_LOUDNESS_DB)
    }

    @Test
    fun equalLoudnessStaysFlatUntilCalibrated() {
        val curve = equalLoudnessCurve(EqualLoudness(enabled = true), Listening(10))
        assertEquals(0.0, curve.gainDb(40.0), 0.0)
    }

    @Test
    fun belowTheThresholdTheCorrectionStopsGrowing() {
        val loudness = EqualLoudness(enabled = true, referencePercent = 70, thresholdPercent = 30)
        val atThreshold = equalLoudnessCurve(loudness, Listening(30)).gainDb(50.0)
        assertEquals(atThreshold, equalLoudnessCurve(loudness, Listening(5)).gainDb(50.0), 1e-9)
    }

    @Test
    fun iso226MatchesTheStandardAt1kHz() {
        // By definition the contour equals its phon value at 1 kHz.
        assertEquals(40.0, Iso226.level(40.0, Iso226.ONE_KHZ_INDEX), 0.1)
        assertEquals(80.0, Iso226.level(80.0, Iso226.ONE_KHZ_INDEX), 0.1)
        // Published 40-phon values: 64.4 dB SPL at 100 Hz, 99.9 dB SPL at 20 Hz.
        assertEquals(64.4, Iso226.contour(40.0).gainDb(100.0), 0.3)
        assertEquals(99.9, Iso226.contour(40.0).gainDb(20.0), 0.3)
    }

    @Test
    fun builtInEffectsAreTranslatedToPlatformUnits() {
        val config = composeBuiltIn(
            Effects(
                bassBoost = BassBoost(enabled = true, strength = 50),
                loudness = Loudness(enabled = true, gainDb = 3.0),
                reverb = Reverb(enabled = false, room = ReverbRoom.PLATE)
            )
        )
        assertEquals(500.toShort(), config.bassBoostStrength)
        assertEquals(300, config.loudnessGainMb)
        assertNull(config.virtualizerStrength)
        assertNull(config.reverb)
    }

    @Test
    fun anImportedBandCannotGoBeyondTheControls() {
        val wild = CompressorBand(
            thresholdDb = 40.0,
            ratio = Double.NaN,
            attackMs = -5.0,
            releaseMs = 1e9,
            kneeDb = -3.0,
            preGainDb = 90.0,
            makeupDb = Double.POSITIVE_INFINITY
        )
        val compressor = Compressor(enabled = true, preset = CompressorPreset.CUSTOM, bands = List(4) { wild })
        composeMbc(Effects(compressor = compressor)).forEach {
            assertTrue(it.thresholdDb <= 0f)
            assertEquals(1f, it.ratio, 0f)
            assertTrue(it.attackMs >= BandLimits.MIN_ATTACK_MS.toFloat())
            assertTrue(it.releaseMs <= BandLimits.MAX_RELEASE_MS.toFloat())
            assertTrue(it.kneeDb >= 0f)
            assertTrue(it.preGainDb <= BandLimits.MAX_GAIN_DB.toFloat())
            assertEquals(0f, it.postGainDb, 0f)
        }
    }
}
