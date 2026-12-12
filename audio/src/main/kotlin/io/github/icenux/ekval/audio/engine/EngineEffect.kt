package io.github.icenux.ekval.audio.engine

import io.github.icenux.ekval.audio.dsp.LimiterConfig

/** The stages of the effect that hold an EQ. */
enum class EqStage { PRE, POST }

/**
 * One instance of the platform effect attached to an audio session. It only stores numbers;
 * deciding which numbers is the job of the composition in `dsp`.
 */
interface EngineEffect {
    /**
     * How many channels the effect really processes. The platform decides it from the output,
     * not from the configuration: a tablet with four speakers has four.
     */
    val channelCount: Int

    fun setInputGain(channel: Int, gainDb: Float)

    fun setEqBand(stage: EqStage, channel: Int, band: Int, cutoffHz: Float, gainDb: Float)

    fun setLimiter(limiter: LimiterConfig)

    fun setEnabled(enabled: Boolean)

    /** Called when another app takes the effect over or the audio server drops it. */
    fun setOnLost(listener: (() -> Unit)?)

    fun release()
}

/** The shape of an effect instance; changing it means creating the effect again. */
data class EffectShape(val frameDurationMs: Float, val bandCount: Int)

fun interface EngineEffectFactory {
    /** Creates the effect on [session]; throws when the platform refuses. */
    fun create(session: Int, shape: EffectShape): EngineEffect
}

/**
 * The stereo channel of the app's configuration that drives [effectChannel] of an effect with
 * [channelCount] channels. Multichannel layouts alternate left and right (front pair, back
 * pair, …); a mono output plays the left channel's settings.
 */
fun sourceChannel(effectChannel: Int, channelCount: Int): Int = if (channelCount < 2) 0 else effectChannel % 2

/** The session id of the global output mix. */
const val GLOBAL_SESSION = 0
