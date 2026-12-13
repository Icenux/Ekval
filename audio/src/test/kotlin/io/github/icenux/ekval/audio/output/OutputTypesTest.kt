package io.github.icenux.ekval.audio.output

import android.media.AudioDeviceInfo
import io.github.icenux.ekval.data.model.OutputType
import org.junit.Assert.assertEquals
import org.junit.Test

class OutputTypesTest {
    @Test
    fun deviceTypesFallIntoTheFourOutputs() {
        assertEquals(OutputType.SPEAKER, outputTypeOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals(OutputType.SPEAKER, outputTypeOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE))
        assertEquals(OutputType.WIRED, outputTypeOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertEquals(OutputType.WIRED, outputTypeOf(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertEquals(OutputType.WIRED, outputTypeOf(AudioDeviceInfo.TYPE_HDMI))
        assertEquals(OutputType.USB, outputTypeOf(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertEquals(OutputType.USB, outputTypeOf(AudioDeviceInfo.TYPE_USB_DEVICE))
        assertEquals(OutputType.BLUETOOTH, outputTypeOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertEquals(OutputType.BLUETOOTH, outputTypeOf(AudioDeviceInfo.TYPE_BLE_HEADSET))
        assertEquals(OutputType.BLUETOOTH, outputTypeOf(AudioDeviceInfo.TYPE_HEARING_AID))
    }

    @Test
    fun unknownAndVirtualDevicesCountAsTheSpeaker() {
        assertEquals(OutputType.SPEAKER, outputTypeOf(AudioDeviceInfo.TYPE_UNKNOWN))
        assertEquals(OutputType.SPEAKER, outputTypeOf(AudioDeviceInfo.TYPE_REMOTE_SUBMIX))
        assertEquals(OutputType.SPEAKER, outputTypeOf(9_999))
        assertEquals(OutputType.SPEAKER, outputTypeOf(emptyList()))
    }

    @Test
    fun headphonesWinWhenSeveralDevicesPlayAtOnce() {
        val speaker = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        assertEquals(OutputType.WIRED, outputTypeOf(listOf(speaker, AudioDeviceInfo.TYPE_WIRED_HEADPHONES)))
        assertEquals(
            OutputType.BLUETOOTH,
            outputTypeOf(listOf(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        )
        assertEquals(
            OutputType.USB,
            outputTypeOf(listOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE))
        )
    }

    @Test
    fun theConnectedOutputsOfATabletWithBluetoothHeadphonesPickTheHeadphones() {
        // What the tablet reports with headphones paired: earpiece, speaker, SCO, A2DP, telephony.
        val connected = listOf(1, 2, 7, 8, 18).filter(::playsMedia)
        assertEquals(listOf(2, 8), connected)
        assertEquals(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, preferred(connected) { it })
    }
}
