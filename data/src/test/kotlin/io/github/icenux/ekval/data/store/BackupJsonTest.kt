package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.ThemeChoice
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupJsonTest {
    private val settings = Settings(
        enabled = true,
        theme = ThemeChoice.AQUA,
        profiles = mapOf(OutputType.BLUETOOTH to Profile(balance = 0.3), OutputType.SPEAKER to Profile(balance = -0.1)),
        presets = listOf(Preset("a", "Evening", Profile(balance = 0.2))),
        changes = mapOf("profile:SPEAKER" to 4L)
    )

    @Test
    fun holdsOnlyProfilesAndPresets() {
        val text = BackupJson.encode(settings)
        val backup = BackupJson.decode(text)
        assertEquals(settings.profiles, backup.profiles)
        assertEquals(settings.presets, backup.presets)
        val keys = SettingsJson.format.parseToJsonElement(text).jsonObject.keys
        assertEquals(setOf("schemaVersion", "kind", "profiles", "presets"), keys)
        assertFalse("AQUA" in text)
    }

    @Test
    fun restoringReplacesTheSameItemsAndKeepsTheOthers() {
        val backup = BackupJson.decode(BackupJson.encode(settings))
        val local = Settings(
            theme = ThemeChoice.LIGHT,
            profiles = mapOf(OutputType.BLUETOOTH to Profile(balance = -1.0), OutputType.USB to Profile(balance = 1.0)),
            presets = listOf(Preset("a", "Old", Profile()), Preset("b", "Mine", Profile()))
        )
        val restored = backup.restoreInto(local)
        assertEquals(ThemeChoice.LIGHT, restored.theme)
        assertEquals(0.3, restored.profileFor(OutputType.BLUETOOTH).balance, 0.0)
        assertEquals(1.0, restored.profileFor(OutputType.USB).balance, 0.0)
        assertEquals(-0.1, restored.profileFor(OutputType.SPEAKER).balance, 0.0)
        assertEquals(listOf("Mine", "Evening"), restored.presets.map { it.name })
    }

    @Test
    fun refusesPresetsNewerFilesAndNonsense() {
        assertThrows(SerializationException::class.java) { BackupJson.decode(PresetJson.encode(settings.presets[0])) }
        assertThrows(NewerSchemaException::class.java) {
            BackupJson.decode("""{"schemaVersion":99,"kind":"ekval-backup"}""")
        }
        assertThrows(SerializationException::class.java) { BackupJson.decode("[1]") }
    }
}
