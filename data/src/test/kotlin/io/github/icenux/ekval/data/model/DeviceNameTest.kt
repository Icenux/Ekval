package io.github.icenux.ekval.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceNameTest {
    @Test
    fun aSystemMarkerBeforeTheNameIsDropped() {
        val device = OutputDevice.of(OutputType.BLUETOOTH, "dontapplycevolumeHeadphones", "00:11:22:33:44:55")
        assertEquals("Headphones", device.name)
    }

    @Test
    fun anOrdinaryNameStaysAsItIs() {
        assertEquals("Dontapply Speaker", OutputDevice.displayName(" Dontapply Speaker "))
    }
}
