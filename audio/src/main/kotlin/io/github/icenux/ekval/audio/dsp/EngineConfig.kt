package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.Correction
import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.Profile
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
    /** Headphone correction per channel and band, in dB. */
    val preEqDb: Array<FloatArray>,
    /** The user's EQ and effect curves per channel and band, in dB. */
    val postEqDb: Array<FloatArray>,
    val limiter: LimiterConfig,
    /** The reduction the attenuator applies, without balance, in dB (zero or negative). */
    val attenuationDb: Double
) {
    val bandCount: Int get() = cutoffsHz.size
}

const val CHANNEL_COUNT = 2

/** Below this the quieter channel is treated as silent. */
const val MUTE_DB = -120.0

private const val AMPLITUDE_DB = 20.0

fun correctionCurve(correction: Correction?): Response {
    if (correction == null || !correction.enabled) return Response.Flat
    return when (val source = correction.source) {
        is CorrectionSource.Graphic -> graphicCurve(source.points)
        is CorrectionSource.Parametric -> parametricCurve(source.filters)
    }
}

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
 * Turns a profile into effect parameters.
 *
 * [extraPostEq] is the sum of the effects that share the post-EQ stage with the user's EQ.
 * With the effect switched off ([enabled] false) everything is flat, so the same effect instance
 * can stay attached and simply pass audio through.
 */
fun composeEngineConfig(
    profile: Profile,
    spec: EngineSpec,
    enabled: Boolean = true,
    extraPostEq: Response = Response.Flat
): EngineConfig {
    val layout = spec.layout
    val cutoffs = FloatArray(layout.bandCount) { layout.cutoffHz(it) }
    if (!enabled) {
        return EngineConfig(
            frameDurationMs = spec.frameDurationMs,
            cutoffsHz = cutoffs,
            inputGainDb = FloatArray(CHANNEL_COUNT),
            preEqDb = Array(CHANNEL_COUNT) { FloatArray(layout.bandCount) },
            postEqDb = Array(CHANNEL_COUNT) { FloatArray(layout.bandCount) },
            limiter = LimiterConfig(false, 0f, 1f, 1f),
            attenuationDb = 0.0
        )
    }
    val pre = layout.sample(correctionCurve(profile.correction))
    val post = Channel.entries.map { channel ->
        layout.sample(nodeCurve(profile.postEq.nodesFor(channel)) + extraPostEq)
    }
    val peakDb = post.maxOf { channel -> channel.indices.maxOf { pre[it] + channel[it] } }
    val attenuation = if (profile.attenuator.automatic) {
        -peakDb.coerceAtLeast(0.0)
    } else {
        profile.attenuator.manualDb.coerceAtMost(0.0)
    }
    val balance = balanceDb(profile.balance)
    return EngineConfig(
        frameDurationMs = spec.frameDurationMs,
        cutoffsHz = cutoffs,
        inputGainDb = FloatArray(CHANNEL_COUNT) { (attenuation + balance[it]).coerceAtLeast(MUTE_DB).toFloat() },
        preEqDb = Array(CHANNEL_COUNT) { FloatArray(layout.bandCount) { band -> pre[band].toFloat() } },
        postEqDb = Array(CHANNEL_COUNT) { channel -> FloatArray(layout.bandCount) { post[channel][it].toFloat() } },
        limiter = LimiterConfig(
            enabled = profile.limiter.enabled,
            thresholdDb = profile.limiter.thresholdDb.toFloat(),
            attackMs = profile.limiter.attackMs.toFloat(),
            releaseMs = profile.limiter.releaseMs.toFloat()
        ),
        attenuationDb = attenuation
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
