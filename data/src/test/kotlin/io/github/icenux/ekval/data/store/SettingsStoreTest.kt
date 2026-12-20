package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.model.AttachMode
import io.github.icenux.ekval.data.model.Attenuator
import io.github.icenux.ekval.data.model.Correction
import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.Limiter
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.ParametricFilter
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Resolution
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.ThemeChoice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val full = Settings(
        enabled = true,
        profiles = mapOf(
            OutputType.BLUETOOTH to Profile(
                correction = Correction(
                    "Headphones A",
                    CorrectionSource.Parametric(listOf(ParametricFilter(FilterType.LOW_SHELF, 105.0, 6.5, 0.7)))
                ),
                postEq = PostEq(linked = false, left = listOf(EqNode(80.0, 3.0)), right = listOf(EqNode(90.0, 2.0))),
                attenuator = Attenuator(automatic = false, manualDb = -4.2),
                limiter = Limiter(enabled = false, thresholdDb = -3.0),
                balance = -0.25
            ),
            OutputType.SPEAKER to Profile(
                correction = Correction(
                    "Speaker",
                    CorrectionSource.Graphic(listOf(EqNode(20.0, -1.0))),
                    enabled = false
                )
            )
        ),
        presets = listOf(Preset("p1", "Evening", Profile(balance = 0.1))),
        theme = ThemeChoice.SAHARA,
        startOnBoot = false,
        attachMode = AttachMode.GLOBAL,
        resolution = Resolution.PRECISE
    )

    @Test
    fun settingsSurviveEncodingAndDecoding() {
        assertEquals(full, SettingsJson.decode(SettingsJson.encode(full)))
    }

    @Test
    fun emptyObjectGivesDefaults() {
        assertEquals(Settings(), SettingsJson.decode("{}"))
    }

    @Test
    fun unknownFieldsFromNewerMinorVersionsAreIgnored() {
        val decoded = SettingsJson.decode("""{"schemaVersion":1,"enabled":true,"somethingNew":{"a":1}}""")
        assertTrue(decoded.enabled)
    }

    @Test
    fun newerSchemaIsRefused() {
        val error = assertThrows(NewerSchemaException::class.java) { SettingsJson.decode("""{"schemaVersion":99}""") }
        assertEquals(99, error.found)
    }

    @Test
    fun invalidTextIsRefusedWithASerializationError() {
        for (text in listOf(
            "",
            "not json",
            "[1,2]",
            """{"schemaVersion":"x"}""",
            """{"profiles":5}""",
            """{"theme":"PINK"}"""
        )) {
            assertThrows("for '$text'", SerializationException::class.java) { SettingsJson.decode(text) }
        }
    }

    @Test
    fun anOutputThatWasNeverSetUpHasAnEmptyProfile() {
        assertEquals(Profile(), Settings().profileFor(OutputType.USB))
        val changed = Settings().withProfile(OutputType.USB, Profile(balance = 0.5))
        assertEquals(0.5, changed.profileFor(OutputType.USB).balance, 0.0)
        assertEquals(Profile(), changed.profileFor(OutputType.WIRED))
    }

    @Test
    fun storeStartsWithDefaultsAndRemembersUpdates() = runTest {
        val file = folder.newFolder().resolve("settings.json")
        val store = SettingsStore.create(file, backgroundScope)
        assertEquals(Settings(), store.settings.first())
        store.update { full }
        // Every update also stamps the profiles and presets it changed, for the sync.
        fun unstamped(settings: Settings) = settings.copy(changes = emptyMap(), removed = emptyMap())
        assertEquals(full, unstamped(store.settings.first()))
        assertEquals(full, unstamped(SettingsJson.decode(file.readText())))
        assertTrue(store.settings.first().changes.isNotEmpty())
    }

    @Test
    fun aCorruptedFileIsReplacedByDefaultsAndACopyOfItIsKept() = runTest {
        val file = folder.newFolder().resolve("settings.json")
        file.writeText("{ this is not json")
        val store = SettingsStore.create(file, backgroundScope)
        assertEquals(Settings(), store.settings.first())
        store.update { it.copy(enabled = true) }
        assertTrue(SettingsJson.decode(file.readText()).enabled)
        val kept = file.resolveSibling("settings.json" + SettingsStore.UNREADABLE_SUFFIX)
        assertEquals("{ this is not json", kept.readText())
    }

    @Test
    fun theCopyOfAnUnreadableFileHoldsOnlyTheLatestOne() = runTest {
        val dir = folder.newFolder()
        val file = dir.resolve("settings.json")
        val kept = dir.resolve("settings.json" + SettingsStore.UNREADABLE_SUFFIX)
        kept.writeText("an older unreadable file")
        file.writeText("""{"theme":"PINK"}""")
        val store = SettingsStore.create(file, backgroundScope)
        assertEquals(Settings(), store.settings.first())
        assertEquals("""{"theme":"PINK"}""", kept.readText())
    }

    @Test
    fun aFileFromANewerVersionIsNotSilentlyOverwrittenWithItsContent() = runTest {
        val file = folder.newFolder().resolve("settings.json")
        file.writeText("""{"schemaVersion":99,"enabled":true}""")
        val store = SettingsStore.create(file, backgroundScope)
        assertFalse(store.settings.first().enabled)
        assertTrue(file.resolveSibling("settings.json" + SettingsStore.UNREADABLE_SUFFIX).readText().contains("99"))
    }
}
