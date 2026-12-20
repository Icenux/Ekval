package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.sync.SyncFile
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Earlier versions wrote a headphone correction into every profile. The app no longer has one,
 * so files written by them must still load, with the correction left out.
 */
class RemovedCorrectionTest {
    private val graphic = """
        {"name": "Model", "enabled": true,
         "source": {"type": "graphic", "points": [{"frequencyHz": 20.0, "gainDb": 1.0}]}}
    """.trimIndent()
    private val parametric = """
        {"name": "Model", "enabled": false,
         "source": {"type": "parametric",
                    "filters": [{"type": "LSC", "frequencyHz": 105.0, "gainDb": 6.5, "q": 0.7}]}}
    """.trimIndent()
    private val profile = """
        {"correction": $graphic,
         "postEq": {"linked": true, "bands": "10", "left": [{"frequencyHz": 1000.0, "gainDb": 3.0}]},
         "balance": 0.2}
    """.trimIndent()
    private val otherProfile = """{"correction": $parametric, "balance": -0.4}"""
    private val nullCorrection = """{"correction": null, "balance": 0.1}"""
    private val preset = """{"id": "p1", "name": "Evening", "profile": $profile, "includesEffects": true}"""

    private fun assertProfile(gain: Double, balance: Double, actual: io.github.icenux.ekval.data.model.Profile) {
        assertEquals(gain, actual.postEq.gainsFor(Channel.LEFT)[5], 1e-9)
        assertEquals(balance, actual.balance, 0.0)
    }

    @Test
    fun settingsWithACorrectionLoad() {
        val settings = SettingsJson.decode(
            """
            {"schemaVersion": 1, "enabled": true,
             "profiles": {"BLUETOOTH": $profile, "SPEAKER": $otherProfile, "WIRED": $nullCorrection},
             "devices": {"BLUETOOTH|Headphones|": {"type": "BLUETOOTH", "name": "Headphones", "profile": $profile}},
             "presets": [$preset]}
            """.trimIndent()
        )
        assertProfile(3.0, 0.2, settings.profileFor(OutputType.BLUETOOTH))
        assertEquals(-0.4, settings.profileFor(OutputType.SPEAKER).balance, 0.0)
        assertEquals(0.1, settings.profileFor(OutputType.WIRED).balance, 0.0)
        assertProfile(3.0, 0.2, settings.devices.values.single().profile)
        assertProfile(3.0, 0.2, settings.presets.single().profile)
    }

    @Test
    fun anExportedPresetWithACorrectionLoads() {
        val read = PresetJson.decode("""{"schemaVersion": 1, "kind": "ekval-preset", "preset": $preset}""")
        assertEquals("Evening", read.name)
        assertProfile(3.0, 0.2, read.profile)
    }

    @Test
    fun aBackupWithACorrectionLoads() {
        val backup = BackupJson.decode(
            """
            {"schemaVersion": 1, "kind": "ekval-backup",
             "profiles": {"BLUETOOTH": $profile, "SPEAKER": $otherProfile}, "presets": [$preset]}
            """.trimIndent()
        )
        assertProfile(3.0, 0.2, backup.profiles!!.getValue(OutputType.BLUETOOTH))
        assertEquals(-0.4, backup.profiles.getValue(OutputType.SPEAKER).balance, 0.0)
        assertProfile(3.0, 0.2, backup.presets!!.single().profile)
    }

    @Test
    fun aSyncFileWithACorrectionLoads() {
        val file = SyncFile.decode(
            """
            {"schemaVersion": 1, "kind": "ekval-sync",
             "profiles": {"USB": $profile}, "presets": [$preset],
             "changes": {"profile:USB": 5, "preset:p1": 6}, "removed": {}}
            """.trimIndent()
        )
        assertProfile(3.0, 0.2, file.profiles.getValue(OutputType.USB))
        assertProfile(3.0, 0.2, file.presets.single().profile)
        assertEquals(2, file.changes.size)
    }
}
