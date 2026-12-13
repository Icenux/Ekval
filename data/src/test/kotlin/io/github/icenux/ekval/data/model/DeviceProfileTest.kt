package io.github.icenux.ekval.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfileTest {
    private val boosted = Profile(postEq = PostEq(left = listOf(EqNode(1000.0, 3.0))))
    private val cut = Profile(postEq = PostEq(left = listOf(EqNode(1000.0, -3.0))))
    private val headphones = OutputDevice.of(OutputType.BLUETOOTH, "Headphones", "00:11:22:33:44:55")

    @Test
    fun onlyBluetoothAndUsbDevicesAreToldApart() {
        assertNull(OutputDevice.of(OutputType.SPEAKER, "Tablet", "x").key)
        assertNull(OutputDevice.of(OutputType.WIRED, "Headset", "").key)
        assertNull(OutputDevice.of(OutputType.USB, " ", "").key)
        assertEquals("USB|DAC|", OutputDevice.of(OutputType.USB, "DAC", "").key)
    }

    @Test
    fun aNewDeviceStartsWithTheProfileOfItsType() {
        val settings = Settings(profiles = mapOf(OutputType.BLUETOOTH to boosted))
        assertEquals(boosted, settings.profileFor(headphones))
    }

    @Test
    fun aRememberedDeviceKeepsItsOwnProfile() {
        val settings = Settings(profiles = mapOf(OutputType.BLUETOOTH to boosted)).withProfile(headphones, cut)
        assertEquals(cut, settings.profileFor(headphones))
        assertEquals(boosted, settings.profileFor(OutputType.BLUETOOTH))
        assertEquals(boosted, settings.profileFor(OutputDevice.of(OutputType.BLUETOOTH, "Other", "66:77")))
        assertEquals("Headphones", settings.devices.values.single().name)
    }

    @Test
    fun outputsWithoutADeviceKeyStoreTheTypeProfile() {
        val settings = Settings().withProfile(OutputDevice(OutputType.SPEAKER), cut)
        assertEquals(cut, settings.profileFor(OutputType.SPEAKER))
        assertTrue(settings.devices.isEmpty())
    }
}
