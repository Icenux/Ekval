package io.github.icenux.ekval.data.sync

import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {
    private val speaker = SyncKey.profile(OutputType.SPEAKER)
    private val bluetooth = SyncKey.profile(OutputType.BLUETOOTH)

    /** Two phones that started from the same settings and then changed them. */
    private val common = Settings(
        profiles = mapOf(OutputType.SPEAKER to Profile(), OutputType.BLUETOOTH to Profile()),
        presets = listOf(Preset("a", "Evening", Profile()))
    ).stampedSince(Settings(), 100)

    @Test
    fun twoPhonesChangingDifferentProfilesKeepBoth() {
        val phoneA = common.copy(profiles = common.profiles + (OutputType.SPEAKER to Profile(balance = 0.5)))
            .stampedSince(common, 200)
        val phoneB = common.copy(profiles = common.profiles + (OutputType.BLUETOOTH to Profile(balance = -0.5)))
            .stampedSince(common, 300)

        val onServer = SyncFile.of(phoneA.mergedWith(SyncFile.of(Settings())))
        val mergedB = phoneB.mergedWith(onServer)
        val mergedA = phoneA.mergedWith(SyncFile.of(mergedB))

        for (merged in listOf(mergedA, mergedB)) {
            assertEquals(0.5, merged.profileFor(OutputType.SPEAKER).balance, 0.0)
            assertEquals(-0.5, merged.profileFor(OutputType.BLUETOOTH).balance, 0.0)
        }
        assertEquals(mergedA.profiles, mergedB.profiles)
    }

    @Test
    fun theLaterChangeOfOneProfileWins() {
        val older = common.copy(profiles = common.profiles + (OutputType.SPEAKER to Profile(balance = 0.1)))
            .stampedSince(common, 200)
        val newer = common.copy(profiles = common.profiles + (OutputType.SPEAKER to Profile(balance = 0.9)))
            .stampedSince(common, 300)
        assertEquals(0.9, older.mergedWith(SyncFile.of(newer)).profileFor(OutputType.SPEAKER).balance, 0.0)
        assertEquals(0.9, newer.mergedWith(SyncFile.of(older)).profileFor(OutputType.SPEAKER).balance, 0.0)
        assertEquals(300L, older.mergedWith(SyncFile.of(newer)).changes[speaker])
    }

    @Test
    fun aDeletionTravelsAndDoesNotComeBack() {
        val deleted = common.copy(presets = emptyList()).stampedSince(common, 200)
        assertTrue(deleted.removed.containsKey(SyncKey.preset("a")))

        val other = common.mergedWith(SyncFile.of(deleted))
        assertTrue(other.presets.isEmpty())
        // The phone that still had the preset does not bring it back to the one that deleted it.
        assertTrue(deleted.mergedWith(SyncFile.of(common)).presets.isEmpty())
    }

    @Test
    fun aChangeAfterTheDeletionBringsTheItemBack() {
        val deleted = common.copy(presets = emptyList()).stampedSince(common, 200)
        val edited = common.copy(presets = listOf(Preset("a", "Night", Profile()))).stampedSince(common, 300)
        val merged = deleted.mergedWith(SyncFile.of(edited))
        assertEquals("Night", merged.presets.single().name)
        assertFalse(merged.removed.containsKey(SyncKey.preset("a")))
    }

    @Test
    fun onlyProfilesAndPresetsAreSynchronized() {
        val local = common.copy(theme = ThemeChoice.LIGHT, enabled = true)
        val remote = SyncFile.of(common.copy(theme = ThemeChoice.AQUA).stampedSince(common, 500))
        val merged = local.mergedWith(remote)
        assertEquals(ThemeChoice.LIGHT, merged.theme)
        assertTrue(merged.enabled)
    }

    @Test
    fun theFileRoundTripsAndKeepsNoDevices() {
        val file = SyncFile.of(common)
        val text = SyncFile.encode(file)
        assertEquals(file, SyncFile.decode(text))
        assertFalse(text.contains("devices"))
        assertNull(SyncKey.outputOf("preset:x"))
        assertEquals(OutputType.BLUETOOTH, SyncKey.outputOf(bluetooth))
    }

    @Test
    fun theOrderOfThePresetsDoesNotMakeTwoFilesDiffer() {
        val first = Preset("1", "One", Profile())
        val second = Preset("2", "Two", Profile())
        val changes = mapOf(SyncKey.preset("1") to 100L, SyncKey.preset("2") to 100L)
        val here = SyncFile(presets = listOf(first, second), changes = changes)
        val there = SyncFile(presets = listOf(second, first), changes = changes)
        assertTrue(here.sameItemsAs(there))
        assertFalse(here.sameItemsAs(there.copy(presets = listOf(second))))
        assertFalse(here.sameItemsAs(there.copy(changes = changes + (SyncKey.preset("1") to 101L))))
    }
}
