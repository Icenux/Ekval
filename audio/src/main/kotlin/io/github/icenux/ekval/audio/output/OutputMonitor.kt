package io.github.icenux.ekval.audio.output

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import io.github.icenux.ekval.data.model.OutputDevice
import io.github.icenux.ekval.data.model.OutputType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Follows which output currently plays media. Needs no permission. It listens while anyone has
 * [start]ed it and not yet [stop]ped: the service while it runs, the app while it is visible.
 */
class OutputMonitor(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val media = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val mutableOutput = MutableStateFlow(current())
    val output: StateFlow<OutputDevice> = mutableOutput.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refreshSoon()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refreshSoon()
    }
    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>?) =
            refresh()
    }

    /** The sample rate of the output mix, which is what the effect runs at. */
    val sampleRate: Int
        get() = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: DEFAULT_SAMPLE_RATE

    private var users = 0

    /** Starts listening for one more user; each call needs its own [stop]. */
    @Synchronized
    fun start() {
        users++
        if (users == 1) {
            audioManager.registerAudioDeviceCallback(deviceCallback, handler)
            audioManager.registerAudioPlaybackCallback(playbackCallback, handler)
        }
        refresh()
    }

    @Synchronized
    fun stop() {
        if (users == 0) return
        users--
        if (users == 0) {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
            audioManager.unregisterAudioPlaybackCallback(playbackCallback)
            handler.removeCallbacksAndMessages(null)
        }
    }

    fun refresh() {
        mutableOutput.value = current()
    }

    /** Routing settles a moment after a device appears or disappears, so look twice. */
    private fun refreshSoon() {
        refresh()
        handler.postDelayed(::refresh, ROUTING_SETTLE_MS)
    }

    private fun current(): OutputDevice {
        // Without the routing permission the system returns no devices here (seen on Android 13);
        // then the connected outputs that can play media decide, by the same order.
        val routed = audioManager.getAudioDevicesForAttributes(media)
        val candidates = routed.ifEmpty {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { playsMedia(it.type) }
        }
        val device = preferred(candidates) { it.type } ?: return OutputDevice(OutputType.SPEAKER)
        return OutputDevice.of(outputTypeOf(device.type), device.productName?.toString(), device.address)
    }

    private companion object {
        const val DEFAULT_SAMPLE_RATE = 48_000
        const val ROUTING_SETTLE_MS = 1_000L
    }
}
