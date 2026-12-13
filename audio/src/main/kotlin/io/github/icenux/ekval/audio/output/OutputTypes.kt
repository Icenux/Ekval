package io.github.icenux.ekval.audio.output

import android.media.AudioDeviceInfo
import io.github.icenux.ekval.data.model.OutputType

/**
 * Sorts the platform's audio device types into the four kinds of output. Bluetooth and USB
 * devices are told apart further by name and address, see [io.github.icenux.ekval.data.model.OutputDevice].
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
    preferred(deviceTypes) { it }?.let(::outputTypeOf) ?: OutputType.SPEAKER

/** The device of [devices] the listener hears, by the same order as [outputTypeOf]. */
fun <T> preferred(devices: List<T>, deviceType: (T) -> Int): T? =
    devices.minByOrNull { PRIORITY.indexOf(outputTypeOf(deviceType(it))) }

private val PRIORITY = listOf(OutputType.BLUETOOTH, OutputType.USB, OutputType.WIRED, OutputType.SPEAKER)

/** Outputs that never play media: the earpiece, call audio and other voice paths. */
fun playsMedia(deviceType: Int): Boolean = deviceType !in VOICE_ONLY

private val VOICE_ONLY = setOf(
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_TELEPHONY,
    AudioDeviceInfo.TYPE_FM,
    AudioDeviceInfo.TYPE_IP,
    AudioDeviceInfo.TYPE_BUS,
    AudioDeviceInfo.TYPE_REMOTE_SUBMIX
)
