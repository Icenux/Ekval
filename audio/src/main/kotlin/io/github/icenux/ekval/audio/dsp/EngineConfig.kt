package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.CompressorPreset
import io.github.icenux.ekval.data.model.Effects
import io.github.icenux.ekval.data.model.Loudness
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.ReverbRoom
import io.github.icenux.ekval.data.model.sanitized
import kotlin.math.abs
import kotlin.math.log10

/** What the audio output looks like to the effect. */
data class EngineSpec(val sampleRate: Int, val frameDurationMs: Float, val maxBands: Int = DEFAULT_BANDS) {
    val blockSize: Int get() = BandLayout.blockSizeFor(sampleRate, frameDurationMs)
    val layout: BandLayout get() = BandLayout.create(sampleRate, blockSize, maxBands)

    companion object {
        const val DEFAULT_BANDS = 96
    }
}

data class LimiterConfig(
    val enabled: Boolean,
    val thresholdDb: Float,
    val attackMs: Float,
    val releaseMs: Float,
    val ratio: Float = LIMITER_RATIO
) {
    private companion object {
        const val LIMITER_RATIO = 10f
    }
}

/**
 * Everything the platform effect is told: one set of numbers per channel. Two configs with the
 * same [frameDurationMs] and band count differ only in parameters, so the effect does not have
 * to be created again to move from one to the other.
 */
class EngineConfig(
    val frameDurationMs: Float,
    val cutoffsHz: FloatArray,
    /** Gain before the EQ per channel (attenuator plus balance), in dB. */
    val inputGainDb: FloatArray,
    /** The first EQ stage per channel and band, in dB: the Bass Tuner gain, which feeds the compressor. */
    val preEqDb: Array<FloatArray>,
    /** The user's EQ and effect curves per channel and band, in dB. */
    val postEqDb: Array<FloatArray>,
    val limiter: LimiterConfig,
    /** The preamp gain before the EQ, without balance, in dB; automatic preamp only lowers. */
    val attenuationDb: Double,
    /** The band compressor, [MBC_BANDS] bands; empty when no effect needs it. */
    val mbc: List<MbcBandConfig> = emptyList(),
    /** The effects built into Android that run beside this one. */
    val builtIn: BuiltInConfig = BuiltInConfig()
) {
    val bandCount: Int get() = cutoffsHz.size
}

/**
 * The effects built into Android, each null while it is off. Strengths are in the platform's
 * units: 0–1000 for bass boost and virtualizer, millibels for the loudness enhancer.
 */
data class BuiltInConfig(
    val bassBoostStrength: Short? = null,
    val loudnessGainMb: Int? = null,
    val virtualizerStrength: Short? = null,
    val reverb: ReverbRoom? = null
) {
    val isEmpty: Boolean
        get() = bassBoostStrength == null && loudnessGainMb == null && virtualizerStrength == null && reverb == null
}

private const val PLATFORM_STRENGTH = 10
private const val MAX_PERCENT = 100
private const val MILLIBELS = 100

/** What the built-in effects of [effects] are told. */
fun composeBuiltIn(effects: Effects): BuiltInConfig = BuiltInConfig(
    bassBoostStrength = effects.bassBoost.takeIf { it.enabled }?.let {
        (it.strength.coerceIn(0, MAX_PERCENT) * PLATFORM_STRENGTH).toShort()
    },
    loudnessGainMb = effects.loudness.takeIf { it.enabled }?.let {
        (it.gainDb.coerceIn(0.0, Loudness.MAX_GAIN_DB) * MILLIBELS).toInt()
    },
    virtualizerStrength = effects.virtualizer.takeIf { it.enabled }?.let {
        (it.strength.coerceIn(0, MAX_PERCENT) * PLATFORM_STRENGTH).toShort()
    },
    reverb = effects.reverb.takeIf { it.enabled }?.room
)

const val CHANNEL_COUNT = 2

/** The manual preamp moves by up to this much either way. */
const val MAX_PREAMP_DB = 12.0

/** Below this the quieter channel is treated as silent. */
const val MUTE_DB = -120.0

private const val AMPLITUDE_DB = 20.0

/** Attenuation of each channel for a balance position in -1..1; only the far side is reduced. */
fun balanceDb(balance: Double): DoubleArray {
    val position = balance.coerceIn(-1.0, 1.0)
    val remaining = 1.0 - abs(position)
    val reduction = if (remaining <= 0.0) MUTE_DB else (AMPLITUDE_DB * log10(remaining)).coerceAtLeast(MUTE_DB)
    return when {
        position > 0.0 -> doubleArrayOf(reduction, 0.0)
        position < 0.0 -> doubleArrayOf(0.0, reduction)
        else -> doubleArrayOf(0.0, 0.0)
    }
}

/**
 * Turns a profile into effect parameters; values out of range are first brought within it
 * ([sanitized]).
 *
 * [extraPostEq] is the sum of the effects that share the post-EQ stage with the user's EQ.
 */
fun composeEngineConfig(
    stored: Profile,
    spec: EngineSpec,
    extraPostEq: Response = Response.Flat,
    listening: Listening = Listening.Full
): EngineConfig {
    // Stored values may come from a file or a server: no band plays beyond the editor's range and
    // no number that is not finite reaches the effect.
    val profile = stored.sanitized()
    val layout = spec.layout
    val cutoffs = FloatArray(layout.bandCount) { layout.cutoffHz(it) }
    val effects = profile.effects
    // The Bass Tuner gain drives the compressor, so it sits before it; everything else after.
    val pre = layout.sample(bassGainCurve(effects.bassTuner))
    val effectsPost = bassPostGainCurve(effects.bassTuner) + clarityCurve(effects.clarity) +
        equalLoudnessCurve(effects.equalLoudness, listening) + extraPostEq
    val post = Channel.entries.map { channel ->
        layout.sample(nodeCurve(profile.postEq.bandNodesFor(channel)) + effectsPost)
    }
    val peakDb = post.maxOf { channel -> channel.indices.maxOf { channel[it] + pre[it] } }
    val attenuation = when {
        !profile.attenuator.enabled -> 0.0
        profile.attenuator.automatic -> -peakDb.coerceAtLeast(0.0)
        else -> profile.attenuator.manualDb.coerceIn(-MAX_PREAMP_DB, MAX_PREAMP_DB)
    }
    val balance = balanceDb(profile.balance)
    return EngineConfig(
        frameDurationMs = spec.frameDurationMs,
        cutoffsHz = cutoffs,
        inputGainDb = FloatArray(CHANNEL_COUNT) { (attenuation + balance[it]).coerceAtLeast(MUTE_DB).toFloat() },
        preEqDb = Array(CHANNEL_COUNT) { FloatArray(layout.bandCount) { pre[it].toFloat() } },
        postEqDb = Array(CHANNEL_COUNT) { channel -> FloatArray(layout.bandCount) { post[channel][it].toFloat() } },
        limiter = LimiterConfig(
            // Levelling is a compressor with a limiter behind it; it does not work without one.
            enabled = profile.limiter.enabled || (
                effects.compressor.enabled && effects.compressor.preset == CompressorPreset.LEVEL
                ),
            thresholdDb = profile.limiter.thresholdDb.toFloat(),
            attackMs = profile.limiter.attackMs.toFloat(),
            releaseMs = profile.limiter.releaseMs.toFloat()
        ),
        attenuationDb = attenuation,
        mbc = composeMbc(effects),
        builtIn = composeBuiltIn(effects)
    )
}

/** Largest and mean absolute difference between two responses over the audible range, in dB. */
data class Deviation(val maxDb: Double, val meanDb: Double)

private const val DEVIATION_POINTS = 512

fun deviation(target: Response, actual: Response): Deviation {
    var max = 0.0
    var sum = 0.0
    val ratio = MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ
    for (i in 0 until DEVIATION_POINTS) {
        val frequency = MIN_FREQUENCY_HZ * Math.pow(ratio, i.toDouble() / (DEVIATION_POINTS - 1))
        val difference = abs(target.gainDb(frequency) - actual.gainDb(frequency))
        if (difference > max) max = difference
        sum += difference
    }
    return Deviation(max, sum / DEVIATION_POINTS)
}
