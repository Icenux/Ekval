package io.github.icenux.ekval.data.sync

import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class StampsTest {
    private val base = Settings(
        profiles = mapOf(OutputType.SPEAKER to Profile()),
        presets = listOf(Preset("a", "A", Profile())),
        changes = mapOf("profile:SPEAKER" to 1L, "preset:a" to 1L)
    )

    @Test
    fun aChangedProfileGetsTheNewTimeAndTheRestKeepsTheirs() {
        val after = base.withProfile(OutputType.SPEAKER, Profile(balance = 0.5)).stampedSince(base, 9)
        assertEquals(mapOf("profile:SPEAKER" to 9L, "preset:a" to 1L), after.changes)
    }

    @Test
    fun otherSettingsDoNotStampAnything() {
        val after = base.copy(enabled = true, autoBackup = false)
        assertSame(after, after.stampedSince(base, 9))
    }

    @Test
    fun aDeletedPresetLeavesARecordAndComingBackClearsIt() {
        val deleted = base.copy(presets = emptyList()).stampedSince(base, 5)
        assertEquals(mapOf("preset:a" to 5L), deleted.removed)
        assertEquals(mapOf("profile:SPEAKER" to 1L), deleted.changes)
        val back = deleted.copy(presets = base.presets).stampedSince(deleted, 7)
        assertEquals(emptyMap<String, Long>(), back.removed)
        assertEquals(7L, back.changes["preset:a"])
    }

    @Test
    fun aNewOutputProfileIsStamped() {
        val after = base.withProfile(OutputType.USB, Profile()).stampedSince(base, 3)
        assertEquals(3L, after.changes[SyncKey.profile(OutputType.USB)])
    }
}
