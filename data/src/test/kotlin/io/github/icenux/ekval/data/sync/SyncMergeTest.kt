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

        val onServer = SyncFile.of(phoneA.mergedWith(SyncFile.of(Settings()), NOW))
        val mergedB = phoneB.mergedWith(onServer, NOW)
        val mergedA = phoneA.mergedWith(SyncFile.of(mergedB), NOW)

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
        assertEquals(0.9, older.mergedWith(SyncFile.of(newer), NOW).profileFor(OutputType.SPEAKER).balance, 0.0)
        assertEquals(0.9, newer.mergedWith(SyncFile.of(older), NOW).profileFor(OutputType.SPEAKER).balance, 0.0)
        assertEquals(300L, older.mergedWith(SyncFile.of(newer), NOW).changes[speaker])
    }

    @Test
    fun aDeletionTravelsAndDoesNotComeBack() {
        val deleted = common.copy(presets = emptyList()).stampedSince(common, 200)
        assertTrue(deleted.removed.containsKey(SyncKey.preset("a")))

        val other = common.mergedWith(SyncFile.of(deleted), NOW)
        assertTrue(other.presets.isEmpty())
        // The phone that still had the preset does not bring it back to the one that deleted it.
        assertTrue(deleted.mergedWith(SyncFile.of(common), NOW).presets.isEmpty())
    }

    @Test
    fun aChangeAfterTheDeletionBringsTheItemBack() {
        val deleted = common.copy(presets = emptyList()).stampedSince(common, 200)
        val edited = common.copy(presets = listOf(Preset("a", "Night", Profile()))).stampedSince(common, 300)
        val merged = deleted.mergedWith(SyncFile.of(edited), NOW)
        assertEquals("Night", merged.presets.single().name)
        assertFalse(merged.removed.containsKey(SyncKey.preset("a")))
    }

    @Test
    fun onlyProfilesAndPresetsAreSynchronized() {
        val local = common.copy(theme = ThemeChoice.LIGHT, enabled = true)
        val remote = SyncFile.of(common.copy(theme = ThemeChoice.AQUA).stampedSince(common, 500))
        val merged = local.mergedWith(remote, NOW)
        assertEquals(ThemeChoice.LIGHT, merged.theme)
        assertTrue(merged.enabled)
    }

    @Test
    fun aDeletionRecordIsKeptUpToItsLimitAndDroppedPastIt() {
        val key = SyncKey.preset("gone")
        val at = 1_000L
        val settings = Settings(removed = mapOf(key to at))
        assertEquals(settings, settings.prunedAt(at + DELETION_KEPT_MS))
        assertTrue(settings.prunedAt(at + DELETION_KEPT_MS + 1).removed.isEmpty())
        // A record from a phone whose clock is ahead stays.
        assertEquals(settings, settings.prunedAt(at - 1))
    }

    @Test
    fun aDeletionJustUnderTheLimitStillDeletesOnTheOtherPhone() {
        val deleted = common.copy(presets = emptyList()).stampedSince(common, 200)
        val now = 200 + DELETION_KEPT_MS - 1
        val merged = common.mergedWith(SyncFile.of(deleted), now)
        assertTrue(merged.presets.isEmpty())
        assertEquals(200L, merged.removed[SyncKey.preset("a")])
        assertNull(merged.changes[SyncKey.preset("a")])
    }

    @Test
    fun anExpiredDeletionStillDeletesWhatIsOlderAndIsThenForgotten() {
        val deleted = common.copy(presets = emptyList()).stampedSince(common, 200)
        val merged = common.mergedWith(SyncFile.of(deleted), 200 + DELETION_KEPT_MS + 1)
        assertTrue(merged.presets.isEmpty())
        assertTrue(merged.removed.isEmpty())
        assertNull(merged.changes[SyncKey.preset("a")])
    }

    @Test
    fun aChangeTimeOfAnItemThatIsNotHereIsDropped() {
        val orphan = SyncKey.preset("dropped")
        val settings = common.copy(changes = common.changes + (orphan to 150L))
        val pruned = settings.prunedAt(NOW)
        assertNull(pruned.changes[orphan])
        assertEquals(common.changes, pruned.changes)
        // A change time from the server without its item is not taken over either.
        val remote = SyncFile.of(common).copy(changes = common.changes + (orphan to 400L))
        assertNull(common.mergedWith(remote, NOW).changes[orphan])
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

    private companion object {
        /** Later than every stamp in these tests and well within the time deletion records are kept. */
        const val NOW = 1_000L
    }
}
