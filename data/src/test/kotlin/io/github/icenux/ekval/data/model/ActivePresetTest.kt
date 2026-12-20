package io.github.icenux.ekval.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivePresetTest {
    private val speaker = OutputDevice(OutputType.SPEAKER)
    private val headphones = OutputDevice.of(OutputType.BLUETOOTH, "Headphones", "00:11:22:33:44:55")
    private val evening = Preset("evening", "Evening", Profile())
    private val podcasts = Preset("podcasts", "Podcasts", Profile())

    @Test
    fun eachOutputRemembersItsOwnPreset() {
        val settings = Settings(presets = listOf(evening, podcasts))
            .withActivePreset(speaker, evening.id)
            .withActivePreset(headphones, podcasts.id)
        assertEquals(evening.id, settings.activePresetFor(speaker))
        assertEquals(podcasts.id, settings.activePresetFor(headphones))
        assertNull(settings.activePresetFor(OutputDevice(OutputType.WIRED)))
    }

    @Test
    fun deletingAPresetForgetsItOnEveryOutput() {
        val settings = Settings(presets = listOf(evening, podcasts))
            .withActivePreset(speaker, evening.id)
            .withActivePreset(headphones, evening.id)
            .withoutPreset(evening.id)
        assertEquals(listOf(podcasts), settings.presets)
        assertNull(settings.activePresetFor(speaker))
        assertNull(settings.activePresetFor(headphones))
    }

    @Test
    fun forgettingADeviceForgetsItsPresetToo() {
        val settings = Settings(presets = listOf(evening))
            .withProfile(headphones, Profile(balance = 0.2))
            .withActivePreset(headphones, evening.id)
            .withActivePreset(speaker, evening.id)
            .withoutDevice(headphones.storeKey)
        assertEquals(emptyMap<String, DeviceProfile>(), settings.devices)
        assertNull(settings.activePresetFor(headphones))
        assertEquals(evening.id, settings.activePresetFor(speaker))
    }
}
