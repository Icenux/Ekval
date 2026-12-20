package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.DeviceProfile
import io.github.icenux.ekval.data.model.OutputDevice
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.ThemeChoice
import io.github.icenux.ekval.data.sync.SyncFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupJsonTest {
    private val headphones = OutputDevice.of(OutputType.BLUETOOTH, "Headphones A", "00:11:22:33:44:55")
    private val dac = OutputDevice.of(OutputType.USB, "DAC B", "card=1;device=0")
    private val unnamed = OutputDevice.of(OutputType.BLUETOOTH, null, "66:77:88:99:AA:BB")

    private val settings = Settings(
        enabled = true,
        theme = ThemeChoice.AQUA,
        profiles = mapOf(OutputType.BLUETOOTH to Profile(balance = 0.3), OutputType.SPEAKER to Profile(balance = -0.1)),
        presets = listOf(Preset("a", "Evening", Profile(balance = 0.2))),
        changes = mapOf("profile:SPEAKER" to 4L)
    ).withProfile(headphones, Profile(balance = 0.5))
        .withProfile(dac, Profile(balance = -0.5))
        .withProfile(unnamed, Profile(balance = 0.9))

    private fun keysOf(text: String) = SettingsJson.format.parseToJsonElement(text).jsonObject.keys

    @Test
    fun holdsOnlyTheChosenParts() {
        for (outputs in listOf(false, true)) {
            for (devices in listOf(false, true)) {
                for (presets in listOf(false, true)) {
                    val text = BackupJson.encode(settings, BackupParts(outputs, devices, presets))
                    val backup = BackupJson.decode(text)
                    assertEquals(settings.profiles.takeIf { outputs }, backup.profiles)
                    assertEquals(settings.presets.takeIf { presets }, backup.presets)
                    assertEquals(
                        if (devices) setOf("Headphones A", "DAC B") else null,
                        backup.devices?.map {
                            it.name
                        }?.toSet()
                    )
                    val expected = setOf("schemaVersion", "kind") +
                        listOfNotNull(
                            "profiles".takeIf {
                                outputs
                            },
                            "devices".takeIf { devices },
                            "presets".takeIf { presets }
                        )
                    assertEquals(expected, keysOf(text))
                    assertFalse("AQUA" in text)
                    assertFalse("00:11:22" in text || "card=1" in text || "66:77" in text)
                    assertFalse("address" in text)
                }
            }
        }
    }

    @Test
    fun theDefaultLeavesDevicesOut() {
        assertEquals(setOf("schemaVersion", "kind", "profiles", "presets"), keysOf(BackupJson.encode(settings)))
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
    fun restoringLeavesAbsentPartsAsTheyAre() {
        val local = Settings(
            profiles = mapOf(OutputType.SPEAKER to Profile(balance = 1.0)),
            presets = listOf(Preset("a", "Mine", Profile()))
        ).withProfile(headphones, Profile(balance = -1.0))
        val onlyDevices = BackupJson.decode(BackupJson.encode(settings, BackupParts(false, true, false)))
        val restored = onlyDevices.restoreInto(local)
        assertEquals(local.profiles, restored.profiles)
        assertEquals(local.presets, restored.presets)
        assertEquals(0.5, restored.profileFor(headphones).balance, 0.0)

        val withoutDevices = BackupJson.decode(BackupJson.encode(settings, BackupParts(true, false, true)))
        assertEquals(-1.0, withoutDevices.restoreInto(local).profileFor(headphones).balance, 0.0)
        assertTrue(withoutDevices.restoreInto(local).waitingDevices.isEmpty())
    }

    @Test
    fun restoredDevicesGoToRememberedOnesOrWaitForTheirFirstConnection() {
        val backup = BackupJson.decode(BackupJson.encode(settings, BackupParts(false, true, false)))
        // The same headphones, seen on this phone with another address; the DAC is new here.
        val here = OutputDevice.of(OutputType.BLUETOOTH, "Headphones A", "12:34:56:78:9A:BC")
        val local = Settings(profiles = mapOf(OutputType.USB to Profile(balance = 0.1))).withProfile(here, Profile())
        val restored = backup.restoreInto(local)
        assertEquals(0.5, restored.profileFor(here).balance, 0.0)
        assertEquals(setOf("USB:DAC B"), restored.waitingDevices.keys)

        val newDac = OutputDevice.of(OutputType.USB, "DAC B", "card=2;device=0")
        assertEquals(-0.5, restored.profileFor(newDac).balance, 0.0)
        val connected = restored.adoptingWaiting(newDac)
        assertTrue(connected.waitingDevices.isEmpty())
        assertEquals(-0.5, connected.devices.getValue(newDac.key!!).profile.balance, 0.0)
        // A second DAC of the same name is another device and starts from its type.
        assertEquals(0.1, connected.profileFor(OutputDevice.of(OutputType.USB, "DAC B", "card=3")).balance, 0.0)
    }

    @Test
    fun anOlderAppReadsANewFileAndThisAppReadsAnOldOne() {
        val newText = BackupJson.encode(settings, BackupParts(true, true, true))
        val old = SettingsJson.format.decodeFromString(OldBackupFile.serializer(), newText)
        assertEquals(settings.profiles, old.profiles)
        assertEquals(settings.presets, old.presets)
        val leftOut = SettingsJson.format.decodeFromString(
            OldBackupFile.serializer(),
            BackupJson.encode(settings, BackupParts(outputs = false, devices = true, presets = false))
        )
        assertTrue(leftOut.profiles.isEmpty() && leftOut.presets.isEmpty())

        val oldText = SettingsJson.format.encodeToString(
            OldBackupFile.serializer(),
            OldBackupFile(settings.profiles, settings.presets)
        )
        val read = BackupJson.decode(oldText)
        assertEquals(settings.profiles, read.profiles)
        assertEquals(settings.presets, read.presets)
        assertNull(read.devices)
    }

    @Test
    fun devicesFromAFileAreCapped() {
        val entries = listOf(
            """{"type":"BLUETOOTH","name":"${"n".repeat(1000)}","profile":{}}""",
            """{"type":"SPEAKER","name":"Speaker","profile":{}}""",
            """{"type":"USB","name":"  ","profile":{}}""",
            """{"type":"USB","name":"Same","profile":{"balance":0.5}}""",
            """{"type":"USB","name":"Same","profile":{"balance":-0.5}}""",
            """{"type":"USB","name":"Odd","profile":{"balance":7}}"""
        ) + List(DeviceProfile.MAX_FROM_FILE) { """{"type":"BLUETOOTH","name":"D$it","profile":{}}""" }
        val devices = BackupJson.decode(
            """{"kind":"ekval-backup","devices":[${entries.joinToString(",")}]}"""
        ).devices!!
        assertEquals(DeviceProfile.MAX_FROM_FILE, devices.size)
        assertEquals(DeviceProfile.MAX_NAME_LENGTH, devices.first().name.length)
        assertTrue(devices.all { it.type == OutputType.BLUETOOTH || it.type == OutputType.USB })
        assertTrue(devices.none { it.name.isBlank() })
        assertEquals(0.5, devices.single { it.name == "Same" }.profile.balance, 0.0)
        assertEquals(1.0, devices.single { it.name == "Odd" }.profile.balance, 0.0)
    }

    @Test
    fun theSyncFileHoldsNoDevices() {
        val restored = BackupJson.decode(BackupJson.encode(settings, BackupParts(devices = true)))
            .restoreInto(Settings())
        assertTrue(restored.waitingDevices.isNotEmpty())
        val text = SyncFile.encode(SyncFile.of(restored))
        assertFalse("Headphones" in text || "DAC" in text || "devices" in text || "00:11" in text)
    }

    @Test
    fun refusesPresetsNewerFilesAndNonsense() {
        assertThrows(SerializationException::class.java) { BackupJson.decode(PresetJson.encode(settings.presets[0])) }
        assertThrows(NewerSchemaException::class.java) {
            BackupJson.decode("""{"schemaVersion":99,"kind":"ekval-backup"}""")
        }
        assertThrows(SerializationException::class.java) { BackupJson.decode("[1]") }
    }

    /** The backup as apps before device profiles knew it. */
    @Serializable
    private data class OldBackupFile(
        val profiles: Map<OutputType, Profile> = emptyMap(),
        val presets: List<Preset> = emptyList(),
        val schemaVersion: Int = Settings.CURRENT_SCHEMA,
        val kind: String = BackupFile.KIND
    )
}
