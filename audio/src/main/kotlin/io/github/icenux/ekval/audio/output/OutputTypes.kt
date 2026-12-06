package io.github.icenux.ekval.audio.output

import android.media.AudioDeviceInfo
import io.github.icenux.ekval.data.model.OutputType

/**
 * Sorts the platform's audio device types into the four outputs the app keeps profiles for.
 * Individual devices are deliberately not told apart: no names or addresses are read.
 */
fun outputTypeOf(deviceType: Int): OutputType = when (deviceType) {
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    AudioDeviceInfo.TYPE_LINE_DIGITAL,
    AudioDeviceInfo.TYPE_AUX_LINE,
    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    AudioDeviceInfo.TYPE_HDMI_EARC -> OutputType.WIRED

    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_DOCK,
    AudioDeviceInfo.TYPE_DOCK_ANALOG -> OutputType.USB

    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_BROADCAST,
    AudioDeviceInfo.TYPE_HEARING_AID -> OutputType.BLUETOOTH

    // The built-in speaker and earpiece, and anything unknown or virtual.
    else -> OutputType.SPEAKER
}

/**
 * The output that plays media when several devices are routed at once: headphones of any kind
 * win over the speaker, because that is what the listener hears.
 */
fun outputTypeOf(deviceTypes: List<Int>): OutputType =
    deviceTypes.map(::outputTypeOf).minByOrNull { PRIORITY.indexOf(it) } ?: OutputType.SPEAKER

private val PRIORITY = listOf(OutputType.BLUETOOTH, OutputType.USB, OutputType.WIRED, OutputType.SPEAKER)
