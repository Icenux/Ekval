package io.github.icenux.ekval.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a pass/fail test: it probes what the audio effects of the device under test accept and
 * prints the findings to logcat under the tag [TAG]. Run it on a device with
 * `./gradlew :audio:connectedDebugAndroidTest` and read `adb logcat -s EkvalProbe`.
 */
@RunWith(AndroidJUnit4::class)
class DeviceProbeTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val audioManager = context.getSystemService(AudioManager::class.java)

    private fun report(line: String) = Log.i(TAG, line)

    private fun config(
        bands: Int,
        frameMs: Float = DEFAULT_FRAME_MS,
        variant: Int = DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION
    ): DynamicsProcessing.Config =
        DynamicsProcessing.Config.Builder(variant, CHANNELS, true, bands, true, MBC_BANDS, true, bands, true)
            .setPreferredFrameDuration(frameMs)
            .build()

    private inline fun <T> probe(name: String, block: () -> T): T? = try {
        block()
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        report("$name: FAILED ${e.javaClass.simpleName}: ${e.message}")
        null
    }

    @Test
    fun device() {
        report("device: sdk=${Build.VERSION.SDK_INT} release=${Build.VERSION.RELEASE}")
        report("output sample rate: ${audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)}")
        report("output frames per buffer: ${audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)}")
    }

    @Test
    fun availableEffects() {
        val known = mapOf(
            AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING to "DynamicsProcessing",
            AudioEffect.EFFECT_TYPE_EQUALIZER to "Equalizer",
            AudioEffect.EFFECT_TYPE_BASS_BOOST to "BassBoost",
            AudioEffect.EFFECT_TYPE_VIRTUALIZER to "Virtualizer",
            AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER to "LoudnessEnhancer",
            AudioEffect.EFFECT_TYPE_PRESET_REVERB to "PresetReverb",
            AudioEffect.EFFECT_TYPE_ENV_REVERB to "EnvironmentalReverb"
        )
        val present = AudioEffect.queryEffects().orEmpty()
        for ((type, name) in known) {
            val found = present.filter { it.type == type }
            report(
                "effect $name: " +
                    if (found.isEmpty()) {
                        "absent"
                    } else {
                        found.joinToString { "${it.name} by ${it.implementor} (${it.connectMode})" }
                    }
            )
        }
    }

    @Test
    fun bandCounts() {
        val session = audioManager.generateAudioSessionId()
        for (bands in listOf(6, 16, 32, 64, 128, 256, 512, 1024)) {
            probe("bands=$bands") {
                val created = SystemClock.elapsedRealtimeNanos()
                val dp = DynamicsProcessing(0, session, config(bands))
                val createMs = (SystemClock.elapsedRealtimeNanos() - created) / NANOS_PER_MILLI
                try {
                    val eq = DynamicsProcessing.Eq(true, true, bands)
                    for (i in 0 until bands) {
                        val cutoff = (MIN_HZ * Math.pow(MAX_HZ / MIN_HZ, (i + 1.0) / bands)).toFloat()
                        eq.setBand(i, DynamicsProcessing.EqBand(true, cutoff, (i % GAIN_CYCLE) - GAIN_OFFSET))
                    }
                    val started = SystemClock.elapsedRealtimeNanos()
                    dp.setPostEqAllChannelsTo(eq)
                    val setMs = (SystemClock.elapsedRealtimeNanos() - started) / NANOS_PER_MILLI
                    val oneStarted = SystemClock.elapsedRealtimeNanos()
                    dp.setPostEqBandAllChannelsTo(0, DynamicsProcessing.EqBand(true, MIN_HZ.toFloat() * 2, 1f))
                    val oneMs = (SystemClock.elapsedRealtimeNanos() - oneStarted) / NANOS_PER_MILLI
                    val last = dp.getPostEqBandByChannelIndex(0, bands - 1)
                    report(
                        "bands=$bands: ok create=${createMs}ms setAll=${setMs}ms setOne=${oneMs}ms " +
                            "readback last cutoff=${last.cutoffFrequency} gain=${last.gain} " +
                            "channels=${dp.channelCount}"
                    )
                } finally {
                    dp.release()
                }
            }
        }
    }

    @Test
    fun frameDurations() {
        val session = audioManager.generateAudioSessionId()
        for (variant in listOf(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION
        )) {
            for (frameMs in listOf(5f, 10f, 21f, 43f, 85f, 171f, 341f, 700f)) {
                probe("variant=$variant frame=$frameMs") {
                    val dp = DynamicsProcessing(0, session, config(BANDS, frameMs, variant))
                    try {
                        report(
                            "variant=$variant frame=$frameMs: ok readback=${dp.config.preferredFrameDuration} " +
                                "variantReadback=${dp.config.variant}"
                        )
                    } finally {
                        dp.release()
                    }
                }
            }
        }
    }

    @Test
    fun valueRanges() {
        val session = audioManager.generateAudioSessionId()
        probe("ranges") {
            val dp = DynamicsProcessing(0, session, config(BANDS))
            try {
                for (gain in listOf(-120f, -60f, -30f, -12f, 12f, 30f, 60f)) {
                    dp.setPostEqBandAllChannelsTo(0, DynamicsProcessing.EqBand(true, 100f, gain))
                    dp.setInputGainAllChannelsTo(gain)
                    report(
                        "gain $gain: band readback=${dp.getPostEqBandByChannelIndex(0, 0).gain} " +
                            "input readback=${dp.getInputGainByChannelIndex(0)}"
                    )
                }
                dp.setInputGainbyChannel(0, -6f)
                dp.setInputGainbyChannel(1, 0f)
                report(
                    "per-channel input gain: L=${dp.getInputGainByChannelIndex(0)} " +
                        "R=${dp.getInputGainByChannelIndex(1)}"
                )
                for (ratio in listOf(0.25f, 0.5f, 1f, 4f, 50f)) {
                    val band = dp.getMbcBandByChannelIndex(0, 0)
                    band.ratio = ratio
                    band.threshold = -30f
                    dp.setMbcBandAllChannelsTo(0, band)
                    report("mbc ratio $ratio: readback=${dp.getMbcBandByChannelIndex(0, 0).ratio}")
                }
                val limiter = dp.getLimiterByChannelIndex(0)
                report(
                    "limiter defaults: enabled=${limiter.isEnabled} threshold=${limiter.threshold} " +
                        "ratio=${limiter.ratio} attack=${limiter.attackTime} release=${limiter.releaseTime} " +
                        "postGain=${limiter.postGain} link=${limiter.linkGroup}"
                )
                report("enable: ${dp.setEnabled(true)} enabled=${dp.enabled} hasControl=${dp.hasControl()}")
            } finally {
                dp.release()
            }
        }
    }

    @Test
    fun globalSession() {
        probe("session 0") {
            val dp = DynamicsProcessing(0, 0, config(BANDS))
            try {
                report(
                    "session 0: created, enable=${dp.setEnabled(true)} enabled=${dp.enabled} " +
                        "hasControl=${dp.hasControl()}"
                )
            } finally {
                dp.release()
            }
        }
    }

    @Test
    fun recreateCost() {
        val session = audioManager.generateAudioSessionId()
        probe("recreate") {
            var dp = DynamicsProcessing(0, session, config(BANDS))
            dp.setEnabled(true)
            val started = SystemClock.elapsedRealtimeNanos()
            repeat(RECREATE_ROUNDS) {
                dp.release()
                dp = DynamicsProcessing(0, session, config(BANDS * 2))
                dp.setEnabled(true)
            }
            val perRoundMs = (SystemClock.elapsedRealtimeNanos() - started) / NANOS_PER_MILLI / RECREATE_ROUNDS
            dp.release()
            report("recreate: ${perRoundMs}ms per release+create+enable")
        }
    }

    @Test
    fun outputDevices() {
        for (device in audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            report(
                "output: type=${device.type} hasName=${device.productName.isNotEmpty()} " +
                    "hasAddress=${device.address.isNotEmpty()} channels=${device.channelCounts.joinToString()} " +
                    "rates=${device.sampleRates.joinToString()}"
            )
        }
        val media = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val routed = audioManager.getAudioDevicesForAttributes(media)
        report("routed for media: ${routed.joinToString { it.type.toString() }}")
        report("speaker type constant=${AudioDeviceInfo.TYPE_BUILTIN_SPEAKER}")
    }

    private companion object {
        const val TAG = "EkvalProbe"
        const val CHANNELS = 2
        const val MBC_BANDS = 4
        const val BANDS = 64
        const val DEFAULT_FRAME_MS = 43f
        const val MIN_HZ = 20.0
        const val MAX_HZ = 20_000.0
        const val GAIN_CYCLE = 7
        const val GAIN_OFFSET = 3f
        const val NANOS_PER_MILLI = 1_000_000.0
        const val RECREATE_ROUNDS = 5
    }
}
