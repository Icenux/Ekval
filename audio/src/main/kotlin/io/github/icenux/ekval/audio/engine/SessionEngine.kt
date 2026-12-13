package io.github.icenux.ekval.audio.engine

import io.github.icenux.ekval.audio.dsp.EngineConfig
import io.github.icenux.ekval.audio.dsp.LimiterConfig
import io.github.icenux.ekval.audio.dsp.MbcBandConfig

/**
 * Keeps one effect instance in step with the wanted configuration and sends the platform only
 * what changed: setting a band is a call across processes, and there are hundreds of bands.
 */
internal class SessionEngine(
    private val session: Int,
    private val factory: EngineEffectFactory,
    private val onLost: () -> Unit
) {
    private var effect: EngineEffect? = null
    private var shape: EffectShape? = null
    private var inputGain = FloatArray(0)
    private var cutoffs = FloatArray(0)
    private var gains: Map<EqStage, Array<FloatArray>> = emptyMap()
    private var limiter: LimiterConfig? = null
    private var mbc: Array<Array<MbcBandConfig?>> = emptyArray()
    private var enabled: Boolean? = null

    val isAttached: Boolean get() = effect != null

    /** Brings the effect to [config]; throws when the platform refuses and leaves it detached. */
    fun apply(config: EngineConfig, active: Boolean) {
        val wanted = EffectShape(config.frameDurationMs, config.bandCount, config.mbc.size)
        if (effect != null && shape != wanted) release()
        val current = effect ?: create(wanted)
        try {
            if (active) {
                push(current, config)
            }
            if (enabled != active) {
                current.setEnabled(active)
                enabled = active
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            release()
            throw e
        }
    }

    private fun create(wanted: EffectShape): EngineEffect {
        val created = factory.create(session, wanted)
        created.setOnLost(onLost)
        effect = created
        shape = wanted
        val channels = created.channelCount
        inputGain = FloatArray(channels) { Float.NaN }
        cutoffs = FloatArray(wanted.bandCount) { Float.NaN }
        gains = EqStage.entries.associateWith { Array(channels) { FloatArray(wanted.bandCount) { Float.NaN } } }
        limiter = null
        mbc = Array(channels) { arrayOfNulls(wanted.mbcBands) }
        enabled = null
        return created
    }

    private fun push(target: EngineEffect, config: EngineConfig) {
        // Every channel the effect processes is set; a channel left out would play unchanged.
        for (channel in inputGain.indices) {
            val gain = config.inputGainDb[sourceChannel(channel, inputGain.size)]
            if (inputGain[channel] != gain) {
                target.setInputGain(channel, gain)
                inputGain[channel] = gain
            }
        }
        pushStage(target, EqStage.PRE, config.cutoffsHz, config.preEqDb)
        pushStage(target, EqStage.POST, config.cutoffsHz, config.postEqDb)
        cutoffs = config.cutoffsHz.copyOf()
        for (channel in mbc.indices) {
            for (band in config.mbc.indices) {
                val wantedBand = config.mbc[band]
                if (mbc[channel][band] != wantedBand) {
                    target.setMbcBand(channel, band, wantedBand)
                    mbc[channel][band] = wantedBand
                }
            }
        }
        if (limiter != config.limiter) {
            target.setLimiter(config.limiter)
            limiter = config.limiter
        }
    }

    private fun pushStage(target: EngineEffect, stage: EqStage, wantedCutoffs: FloatArray, wanted: Array<FloatArray>) {
        val sent = gains.getValue(stage)
        for (channel in sent.indices) {
            val source = wanted[sourceChannel(channel, sent.size)]
            for (band in wantedCutoffs.indices) {
                val gain = source[band]
                if (sent[channel][band] != gain || cutoffs[band] != wantedCutoffs[band]) {
                    target.setEqBand(stage, channel, band, wantedCutoffs[band], gain)
                    sent[channel][band] = gain
                }
            }
        }
    }

    fun release() {
        val current = effect ?: return
        effect = null
        shape = null
        enabled = null
        try {
            current.setOnLost(null)
            current.release()
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: RuntimeException) {
            // The effect is already gone; there is nothing left to release.
        }
    }
}
