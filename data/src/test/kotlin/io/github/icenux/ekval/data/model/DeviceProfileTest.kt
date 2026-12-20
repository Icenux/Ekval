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

    @Test
    fun onlyDevicesWithARealNameCanLeaveThePhone() {
        val settings = Settings()
            .withProfile(headphones, cut)
            .withProfile(OutputDevice.of(OutputType.BLUETOOTH, "Headphones", "AA:BB"), boosted)
            .withProfile(OutputDevice.of(OutputType.USB, null, "card=1"), cut)
        assertEquals(listOf(DeviceProfile(OutputType.BLUETOOTH, "Headphones", cut)), settings.namedDevices())
    }

    @Test
    fun aWaitingProfileIsUsedAtTheFirstConnectionAndThenBelongsToTheDevice() {
        val waiting = Settings(profiles = mapOf(OutputType.BLUETOOTH to boosted))
            .withRestoredDevices(listOf(DeviceProfile(OutputType.BLUETOOTH, "Headphones", cut)))
        assertEquals(cut, waiting.profileFor(headphones))
        assertEquals(Profile(), waiting.profileFor(OutputDevice.of(OutputType.USB, "Headphones", "x")))
        val adopted = waiting.adoptingWaiting(headphones)
        assertEquals(cut, adopted.devices.getValue(headphones.key!!).profile)
        assertTrue(adopted.waitingDevices.isEmpty())
        assertEquals(adopted, adopted.adoptingWaiting(headphones))
        // Editing before the adoption also ends the wait.
        val edited = waiting.withProfile(headphones, boosted)
        assertTrue(edited.waitingDevices.isEmpty())
        assertEquals(boosted, edited.profileFor(headphones))
    }

    @Test
    fun forgettingRemovesTheWaitingProfileToo() {
        val other = OutputDevice.of(OutputType.USB, "DAC", "card=1")
        val settings = Settings()
            .withProfile(other, cut)
            .copy(waitingDevices = mapOf("USB:DAC" to DeviceProfile(OutputType.USB, "DAC", boosted)))
        val forgotten = settings.withoutDevice(other.key!!)
        assertTrue(forgotten.devices.isEmpty())
        assertTrue(forgotten.waitingDevices.isEmpty())
        val waiting = Settings().withRestoredDevices(listOf(DeviceProfile(OutputType.BLUETOOTH, "Headphones", cut)))
        assertTrue(waiting.withoutDevice("BLUETOOTH:Headphones").waitingDevices.isEmpty())
    }
}
