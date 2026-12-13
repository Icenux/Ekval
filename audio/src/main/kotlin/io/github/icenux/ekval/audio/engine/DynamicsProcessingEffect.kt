package io.github.icenux.ekval.audio.engine

import android.media.audiofx.DynamicsProcessing
import io.github.icenux.ekval.audio.dsp.CHANNEL_COUNT
import io.github.icenux.ekval.audio.dsp.LimiterConfig
import io.github.icenux.ekval.audio.dsp.MbcBandConfig

/** [EngineEffect] on top of the platform's `DynamicsProcessing`. */
class DynamicsProcessingEffect(session: Int, shape: EffectShape) : EngineEffect {
    private val effect = DynamicsProcessing(
        PRIORITY,
        session,
        DynamicsProcessing.Config.Builder(
            // The time-resolution variant is not implemented by the platform.
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            CHANNEL_COUNT,
            true,
            shape.bandCount,
            shape.mbcBands > 0,
            shape.mbcBands,
            true,
            shape.bandCount,
            true
        ).setPreferredFrameDuration(shape.frameDurationMs).build()
    )

    override val channelCount: Int = effect.channelCount

    override fun setInputGain(channel: Int, gainDb: Float) {
        effect.setInputGainbyChannel(channel, gainDb)
    }

    override fun setEqBand(stage: EqStage, channel: Int, band: Int, cutoffHz: Float, gainDb: Float) {
        // Bands always stay enabled: the platform applies the input gain twice to a disabled
        // pre-EQ band.
        val eqBand = DynamicsProcessing.EqBand(true, cutoffHz, gainDb)
        when (stage) {
            EqStage.PRE -> effect.setPreEqBandByChannelIndex(channel, band, eqBand)
            EqStage.POST -> effect.setPostEqBandByChannelIndex(channel, band, eqBand)
        }
    }

    override fun setLimiter(limiter: LimiterConfig) {
        effect.setLimiterAllChannelsTo(
            DynamicsProcessing.Limiter(
                true,
                limiter.enabled,
                LINK_GROUP,
                limiter.attackMs,
                limiter.releaseMs,
                limiter.ratio,
                limiter.thresholdDb,
                0f
            )
        )
    }

    override fun setMbcBand(channel: Int, band: Int, config: MbcBandConfig) {
        effect.setMbcBandByChannelIndex(
            channel,
            band,
            DynamicsProcessing.MbcBand(
                true,
                config.cutoffHz,
                config.attackMs,
                config.releaseMs,
                config.ratio,
                config.thresholdDb,
                config.kneeDb,
                NOISE_GATE_DB,
                1f,
                config.preGainDb,
                config.postGainDb
            )
        )
    }

    override fun setEnabled(enabled: Boolean) {
        effect.enabled = enabled
    }

    override fun setOnLost(listener: (() -> Unit)?) {
        if (listener == null) {
            effect.setControlStatusListener(null)
        } else {
            effect.setControlStatusListener { _, controlGranted -> if (!controlGranted) listener() }
        }
    }

    override fun release() {
        effect.release()
    }

    companion object {
        /** Above the default so that the app keeps control when another client opens the effect. */
        private const val PRIORITY = 100

        /** Both channels share one limiter group, so the stereo image does not shift. */
        private const val LINK_GROUP = 0

        /** The compressor bands never gate. */
        private const val NOISE_GATE_DB = -90f

        val Factory = EngineEffectFactory(::DynamicsProcessingEffect)

        /** The device implements the platform effect the whole app is built on. */
        fun supported(): Boolean = try {
            android.media.audiofx.AudioEffect.queryEffects().orEmpty()
                .any { it.type == android.media.audiofx.AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING }
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: RuntimeException) {
            false
        }
    }
}
