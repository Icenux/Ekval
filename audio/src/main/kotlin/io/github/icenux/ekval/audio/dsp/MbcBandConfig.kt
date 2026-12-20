package io.github.icenux.ekval.audio.dsp

/** One band of the platform's band compressor; [cutoffHz] is its upper edge. */
data class MbcBandConfig(
    val cutoffHz: Float,
    val attackMs: Float,
    val releaseMs: Float,
    val ratio: Float,
    val thresholdDb: Float,
    val kneeDb: Float,
    val preGainDb: Float,
    val postGainDb: Float
)
