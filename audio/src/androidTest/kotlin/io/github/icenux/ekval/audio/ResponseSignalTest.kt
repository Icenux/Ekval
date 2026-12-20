package io.github.icenux.ekval.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.audiofx.AudioEffect
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.icenux.ekval.audio.dsp.EngineSpec
import io.github.icenux.ekval.audio.dsp.composeEngineConfig
import io.github.icenux.ekval.audio.engine.DynamicsProcessingEffect
import io.github.icenux.ekval.audio.engine.EffectBackend
import io.github.icenux.ekval.audio.engine.SessionStatus
import io.github.icenux.ekval.data.model.Attenuator
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.Limiter
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Profile
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plays a measurement signal through the real effect so that the played frequency response can
 * be compared with the computed one. The level after the effect cannot be read on the device
 * (the platform's Visualizer taps the signal before other effects), so the output has to be
 * recorded outside. One run plays silence and then the tones, either with a flat curve or with
 * an EQ; comparing the recordings of both runs gives the played response. The expected gain of
 * every tone is printed to logcat under the tag `EkvalProbe`.
 *
 * Instrumentation arguments: `frameMs` selects the frame duration (default 40) and `curve` is
 * `flat`, `eq` (default) or `external`. With `external` the test creates no effect itself: it
 * announces its audio session the way a music player does and leaves the effect to the
 * installed app, which checks the whole path from another app's playback to the output.
 */
@RunWith(AndroidJUnit4::class)
class ResponseSignalTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val audioManager = context.getSystemService(AudioManager::class.java)

    @Test
    fun playMeasurementSignal() {
        val frameMs = InstrumentationRegistry.getArguments().getString("frameMs")?.toFloat() ?: DEFAULT_FRAME_MS
        val sampleRate = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE).toInt()
        val session = audioManager.generateAudioSessionId()
        val track = createTrack(sampleRate, session)
        val spec = EngineSpec(sampleRate = sampleRate, frameDurationMs = frameMs)
        val profile = Profile(
            postEq = PostEq(left = listOf(EqNode(100.0, 6.0), EqNode(1000.0, -6.0), EqNode(8000.0, 4.0))),
            attenuator = Attenuator(automatic = false, manualDb = 0.0),
            limiter = Limiter(enabled = false)
        )
        val config = composeEngineConfig(profile, spec)
        val flat = composeEngineConfig(profile.copy(postEq = PostEq()), spec)
        val layout = spec.layout
        val tones =
            DoubleArray(TONES) { FIRST_TONE_HZ * (LAST_TONE_HZ / FIRST_TONE_HZ).pow(it.toDouble() / (TONES - 1)) }
        Log.i(TAG, "signal: rate=$sampleRate frameMs=$frameMs block=${spec.blockSize} bands=${layout.bandCount}")
        for (tone in tones) {
            Log.i(TAG, "expect $tone ${config.postEqDb[0][layout.bandAt(tone)]}")
        }

        val arguments = InstrumentationRegistry.getArguments()
        if (arguments.getString("curve") == "external") {
            playAnnounced(track, sampleRate, session, tones)
            return
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val backend = EffectBackend(DynamicsProcessingEffect.Factory, scope)
        backend.setSessions(setOf(session))
        backend.update(if (arguments.getString("curve") == "flat") flat else config, active = true)
        waitUntil { backend.state.value.sessions[session] == SessionStatus.ATTACHED }
        try {
            playSignal(track, sampleRate, tones)
        } finally {
            backend.setSessions(emptySet())
            waitUntil { backend.state.value.sessions.isEmpty() }
            scope.cancel()
            track.release()
        }
    }

    private fun playAnnounced(track: AudioTrack, sampleRate: Int, session: Int, tones: DoubleArray) {
        fun announce(action: String) = context.sendBroadcast(
            Intent(action)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, session)
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        )
        announce(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
        try {
            playSignal(track, sampleRate, tones)
        } finally {
            announce(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            track.release()
        }
    }

    private fun playSignal(track: AudioTrack, sampleRate: Int, tones: DoubleArray) {
        track.play()
        write(track, sampleRate, LEAD_IN_SECONDS, null)
        write(track, sampleRate, TONE_SECONDS, tones)
        write(track, sampleRate, 1.0, null)
        track.stop()
    }

    private fun createTrack(sampleRate: Int, session: Int): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()
        )
        .setSessionId(session)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build()

    /** Writes [seconds] of the sum of [tones], or of silence when [tones] is null. */
    private fun write(track: AudioTrack, sampleRate: Int, seconds: Double, tones: DoubleArray?) {
        val frames = (seconds * sampleRate).toInt()
        val buffer = FloatArray(frames * 2)
        if (tones != null) {
            for (tone in tones) {
                val step = 2 * PI * tone / sampleRate
                for (i in 0 until frames) {
                    val sample = (TONE_AMPLITUDE * sin(step * i)).toFloat()
                    buffer[2 * i] += sample
                    buffer[2 * i + 1] += sample
                }
            }
        }
        track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + WAIT_MS
        while (!condition()) {
            assertTrue("timed out waiting for the audio engine", SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(POLL_MS)
        }
    }

    private companion object {
        const val TAG = "EkvalProbe"
        const val DEFAULT_FRAME_MS = 40f
        const val TONES = 40
        const val FIRST_TONE_HZ = 30.0
        const val LAST_TONE_HZ = 16_000.0
        const val TONE_AMPLITUDE = 0.01
        const val LEAD_IN_SECONDS = 3.0
        const val TONE_SECONDS = 10.0
        const val WAIT_MS = 30_000L
        const val POLL_MS = 50L
    }
}
