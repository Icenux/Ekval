package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.BandSet
import io.github.icenux.ekval.data.model.BuiltInPreset
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.Correction
import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PresetJsonTest {
    private val correction =
        Correction("Model", CorrectionSource.Graphic(listOf(EqNode(20.0, 1.0), EqNode(20_000.0, -1.0))))
    private val preset = Preset(
        id = "a1",
        name = "Evening",
        profile = Profile(
            correction = correction,
            postEq = PostEq(bands = BandSet.THIRTY_ONE).withBandGain(Channel.LEFT, 3, 4.5),
            balance = 0.3
        )
    )

    @Test
    fun aPresetComesBackWithTheSameCurve() {
        val back = PresetJson.decode(PresetJson.encode(preset))
        assertEquals(preset, back)
        assertEquals(preset.profile.postEq.gainsFor(Channel.LEFT), back.profile.postEq.gainsFor(Channel.LEFT))
    }

    @Test
    fun theFileCarriesItsKindAndSchemaVersion() {
        val text = PresetJson.encode(preset)
        assertTrue(text.contains("\"kind\": \"ekval-preset\""))
        assertTrue(text.contains("\"schemaVersion\": ${Settings.CURRENT_SCHEMA}"))
    }

    @Test
    fun aNewerSchemaIsRefused() {
        val newer = PresetJson.encode(preset).replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        try {
            PresetJson.decode(newer)
            fail("expected NewerSchemaException")
        } catch (e: NewerSchemaException) {
            assertEquals(99, e.found)
        }
    }

    @Test
    fun anOlderFileWithoutBandsIsConverted() {
        // Written before the post-EQ had a band set: free points, no "bands" field, no version.
        val old = """
            {"kind": "ekval-preset",
             "preset": {"id": "o", "name": "Old", "profile": {"postEq": {"left": [{"frequencyHz": 1000.0, "gainDb": 3.0}]}}}}
        """.trimIndent()
        val read = PresetJson.decode(old)
        assertEquals(BandSet.TEN, read.profile.postEq.bands)
        assertEquals(3.0, read.profile.postEq.gainsFor(Channel.LEFT)[5], 1e-9)
        assertTrue(read.includesEffects)
    }

    @Test
    fun otherFilesAreRefused() {
        for (text in listOf("", "[]", "{}", "{\"kind\": \"something\"}", "{\"kind\": \"ekval-preset\"}", "not json")) {
            try {
                PresetJson.decode(text)
                fail("expected an error for $text")
            } catch (expected: SerializationException) {
                assertTrue(expected.message != null)
            }
        }
    }

    @Test
    fun fileNamesAreSafe() {
        assertEquals("a_b_c.ekval.json", PresetJson.fileName("a/b:c"))
        assertEquals("preset.ekval.json", PresetJson.fileName("  "))
    }

    @Test
    fun loadingWithoutEffectsKeepsTheBalance() {
        val current = Profile(balance = -0.5)
        assertEquals(0.3, preset.appliedTo(current).balance, 0.0)
        assertEquals(-0.5, preset.copy(includesEffects = false).appliedTo(current).balance, 0.0)
        assertTrue(preset.changesCorrection(current))
        assertFalse(preset.changesCorrection(current.copy(correction = correction)))
    }

    @Test
    fun builtInPresetsChangeOnlyThePostEq() {
        val current = Profile(correction = correction, balance = 0.4)
        for (builtIn in BuiltInPreset.entries) {
            val applied = builtIn.appliedTo(current)
            assertEquals(correction, applied.correction)
            assertEquals(0.4, applied.balance, 0.0)
            assertEquals(BandSet.TEN.count, applied.postEq.gainsFor(Channel.LEFT).size)
        }
        assertTrue(BuiltInPreset.FLAT.postEq.gainsFor(Channel.LEFT).all { it == 0.0 })
        assertEquals(6.0, BuiltInPreset.BASS.postEq.gainsFor(Channel.LEFT).first(), 0.0)
        assertEquals(6.0, BuiltInPreset.TREBLE.postEq.gainsFor(Channel.LEFT).last(), 0.0)
    }
}
