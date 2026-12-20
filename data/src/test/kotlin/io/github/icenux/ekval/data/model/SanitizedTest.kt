package io.github.icenux.ekval.data.model

import io.github.icenux.ekval.data.store.BackupJson
import io.github.icenux.ekval.data.store.PresetJson
import io.github.icenux.ekval.data.store.SettingsJson
import io.github.icenux.ekval.data.sync.SyncFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SanitizedTest {
    private val loud = PostEq(left = listOf(EqNode(1_000.0, 60.0), EqNode(4_000.0, -60.0)))

    @Test
    fun bandsAreKeptWithinTheEditorsRange() {
        val gains = loud.sanitized().gainsFor(Channel.LEFT)
        assertEquals(PostEq.MAX_GAIN_DB, gains.max(), 0.0)
        assertEquals(-PostEq.MAX_GAIN_DB, gains.min(), 0.0)
    }

    @Test
    fun numbersThatAreNotFiniteBecomeHarmless() {
        val profile = Profile(
            postEq = PostEq(
                left = listOf(EqNode(Double.NaN, 3.0), EqNode(1_000.0, Double.POSITIVE_INFINITY)),
                right = listOf(EqNode(Double.NEGATIVE_INFINITY, 1.0))
            ),
            attenuator = Attenuator(automatic = false, manualDb = Double.NaN),
            limiter = Limiter(thresholdDb = Double.NaN),
            balance = Double.NaN,
            effects = Effects(
                clarity = Clarity(gainDb = Double.POSITIVE_INFINITY),
                compressor = Compressor(bands = listOf(CompressorBand(ratio = Double.NaN)))
            )
        ).sanitized()
        assertEquals(listOf(EqNode(1_000.0, 0.0)), profile.postEq.left)
        assertEquals(emptyList<EqNode>(), profile.postEq.right)
        assertEquals(0.0, profile.attenuator.manualDb, 0.0)
        assertEquals(Limiter().thresholdDb, profile.limiter.thresholdDb, 0.0)
        assertEquals(0.0, profile.balance, 0.0)
        assertEquals(Clarity().gainDb, profile.effects.clarity.gainDb, 0.0)
        assertEquals(CompressorBand().ratio, profile.effects.compressor.bands.single().ratio, 0.0)
    }

    @Test
    fun valuesTheAppCanSetStayAsTheyAre() {
        val profile = Profile(
            postEq = PostEq(left = listOf(EqNode(80.0, 12.0), EqNode(8_000.0, -3.5))),
            attenuator = Attenuator(automatic = false, manualDb = -4.0),
            balance = -0.25
        )
        assertEquals(profile, profile.sanitized())
    }

    @Test
    fun importedPresetsBackupsSyncFilesAndSettingsAreBroughtWithinRange() {
        val profile = """{"postEq":{"left":[{"frequencyHz":1000,"gainDb":60},{"frequencyHz":2000,"gainDb":-0.5}]}}"""
        val preset = """{"id":"p","name":"Loud","profile":$profile}"""
        val decoded = listOf(
            PresetJson.decode("""{"kind":"ekval-preset","preset":$preset}""").profile,
            BackupJson.decode("""{"kind":"ekval-backup","profiles":{"SPEAKER":$profile}}""")
                .profiles!!.getValue(OutputType.SPEAKER),
            BackupJson.decode("""{"kind":"ekval-backup","presets":[$preset]}""").presets!!.single().profile,
            SyncFile.decode("""{"kind":"ekval-sync","profiles":{"USB":$profile}}""").profiles.getValue(OutputType.USB),
            SyncFile.decode("""{"kind":"ekval-sync","presets":[$preset]}""").presets.single().profile,
            SettingsJson.decode("""{"profiles":{"WIRED":$profile}}""").profileFor(OutputType.WIRED)
        )
        for (it in decoded) {
            assertEquals(listOf(EqNode(1_000.0, PostEq.MAX_GAIN_DB), EqNode(2_000.0, -0.5)), it.postEq.left)
            assertTrue(it.postEq.gainsFor(Channel.LEFT).all { gain -> gain <= PostEq.MAX_GAIN_DB })
        }
    }

    @Test
    fun presetNamesAreCutToWhatTheSaveDialogAllows() {
        val long = "x".repeat(Preset.MAX_NAME_LENGTH * 3)
        assertEquals(Preset.MAX_NAME_LENGTH, Preset("p", long, Profile()).sanitized().name.length)
        assertEquals("Evening", Preset("p", "Evening", Profile()).sanitized().name)
    }

    @Test
    fun ownPresetsFromAFileAreCappedAndTheirIdsKeptApart() {
        val first = Preset("a", "First", Profile(balance = 0.1))
        val presets = listOf(
            first,
            Preset("a", "Second with the same id", Profile(balance = 0.2)),
            Preset(BuiltInPreset.BASS.id, "Pretends to be built in", Profile()),
            Preset("b", "y".repeat(Preset.MAX_NAME_LENGTH + 1), Profile())
        ) + List(Preset.MAX_OWN + 50) { Preset("many-$it", "Many $it", Profile()) }
        val kept = presets.sanitizedOwn()
        assertEquals(Preset.MAX_OWN, kept.size)
        assertEquals(first, kept[0])
        assertEquals(kept.size, kept.map { it.id }.toSet().size)
        assertTrue(kept.none { it.id == BuiltInPreset.BASS.id })
        assertEquals(Preset.MAX_NAME_LENGTH, kept[1].name.length)
    }

    @Test
    fun backupsAndSyncFilesApplyThePresetLimits() {
        val presets = (
            listOf(
                """{"id":"a","name":"${"n".repeat(500)}","profile":{}}""",
                """{"id":"a","name":"Again","profile":{}}""",
                """{"id":"${BuiltInPreset.FLAT.id}","name":"Flat","profile":{}}"""
            ) + List(Preset.MAX_OWN + 1) { """{"id":"p$it","name":"P$it","profile":{}}""" }
            ).joinToString(",")
        val fromBackup = BackupJson.decode("""{"kind":"ekval-backup","presets":[$presets]}""").presets!!
        val fromSync = SyncFile.decode("""{"kind":"ekval-sync","presets":[$presets]}""").presets
        for (read in listOf(fromBackup, fromSync)) {
            assertEquals(Preset.MAX_OWN, read.size)
            assertEquals("a", read.first().id)
            assertEquals(Preset.MAX_NAME_LENGTH, read.first().name.length)
            assertTrue(read.none { it.id == BuiltInPreset.FLAT.id })
        }
    }
}
