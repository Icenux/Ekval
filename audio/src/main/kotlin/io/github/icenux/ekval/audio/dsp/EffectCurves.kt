package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.BassTuner
import io.github.icenux.ekval.data.model.Clarity
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.EqualLoudness
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import io.github.icenux.ekval.data.model.Profile
import kotlin.math.log10
import kotlin.math.pow

/** The slope of the shelves the effects use: a Butterworth Q, no overshoot. */
private const val SHELF_Q = 0.707

private fun shelf(type: FilterType, frequencyHz: Double, gainDb: Double): Response =
    if (gainDb == 0.0) Response.Flat else parametricCurve(listOf(ParametricFilter(type, frequencyHz, gainDb, SHELF_Q)))

/** Clarity: a treble shelf at a fixed frequency. */
fun clarityCurve(clarity: Clarity): Response = if (!clarity.enabled) {
    Response.Flat
} else {
    shelf(FilterType.HIGH_SHELF, Clarity.FREQUENCY_HZ, clarity.gainDb.coerceIn(0.0, Clarity.MAX_GAIN_DB))
}

/** Bass Tuner gain, before the compressor. */
fun bassGainCurve(bass: BassTuner): Response = if (!bass.enabled) {
    Response.Flat
} else {
    shelf(FilterType.LOW_SHELF, bass.cutoffHz, bass.gainDb.coerceIn(-BassTuner.MAX_GAIN_DB, BassTuner.MAX_GAIN_DB))
}

/** Bass Tuner post-gain, after the compressor. */
fun bassPostGainCurve(bass: BassTuner): Response = if (!bass.enabled) {
    Response.Flat
} else {
    shelf(FilterType.LOW_SHELF, bass.cutoffHz, bass.postGainDb.coerceIn(-BassTuner.MAX_GAIN_DB, BassTuner.MAX_GAIN_DB))
}

/** What the listener has set the system volume to. */
data class Listening(val volumePercent: Int) {
    companion object {
        /** Full volume: equal loudness adds nothing. */
        val Full = Listening(MAX_PERCENT)
    }
}

private const val MAX_PERCENT = 100

/**
 * The level of a volume step relative to full volume, in dB. Android's default media volume curve
 * (the same on most devices); with Bluetooth absolute volume the headphones follow a similar one.
 */
fun volumeDb(percent: Int): Double {
    val p = percent.coerceIn(1, MAX_PERCENT).toDouble()
    val upper = VOLUME_CURVE.indexOfFirst { it.first >= p }
    if (upper <= 0) return VOLUME_CURVE.first().second
    val (p0, db0) = VOLUME_CURVE[upper - 1]
    val (p1, db1) = VOLUME_CURVE[upper]
    return db0 + (db1 - db0) * (p - p0) / (p1 - p0)
}

private val VOLUME_CURVE = listOf(1.0 to -58.0, 20.0 to -40.0, 60.0 to -17.0, 100.0 to 0.0)

/** The loudness at which the calibrated volume plays, in phon: music at a natural level. */
const val REFERENCE_PHON = 80.0
private const val MIN_PHON = 20.0

/** Equal loudness adds at most this much at any frequency. */
const val MAX_LOUDNESS_DB = 12.0

/** The loudness level the listener hears at [listening], in phon; never above the reference. */
fun listeningPhon(loudness: EqualLoudness, listening: Listening): Double {
    val reference = loudness.referencePercent ?: return REFERENCE_PHON
    val volume = listening.volumePercent.coerceAtLeast(loudness.thresholdPercent).coerceAtMost(reference)
    return (REFERENCE_PHON + volumeDb(volume) - volumeDb(reference)).coerceIn(MIN_PHON, REFERENCE_PHON)
}

/**
 * Equal loudness: how much the ear loses at [listening] compared with the reference level, as
 * the difference of two equal-loudness contours normalised at 1 kHz. Only boosts.
 */
fun equalLoudnessCurve(loudness: EqualLoudness, listening: Listening): Response {
    if (!loudness.enabled || !loudness.calibrated) return Response.Flat
    val phon = listeningPhon(loudness, listening)
    if (phon >= REFERENCE_PHON) return Response.Flat
    val quiet = Iso226.contour(phon)
    val reference = Iso226.contour(REFERENCE_PHON)
    val quietAt1k = Iso226.level(phon, Iso226.ONE_KHZ_INDEX)
    val referenceAt1k = Iso226.level(REFERENCE_PHON, Iso226.ONE_KHZ_INDEX)
    return Response { frequency ->
        ((quiet.gainDb(frequency) - quietAt1k) - (reference.gainDb(frequency) - referenceAt1k))
            .coerceIn(0.0, MAX_LOUDNESS_DB)
    }
}

/** Everything the effects add to the EQ stages, for the curve on the EQ screen. */
fun effectsCurve(profile: Profile, listening: Listening): Response {
    val effects = profile.effects
    return bassGainCurve(effects.bassTuner) + bassPostGainCurve(effects.bassTuner) +
        clarityCurve(effects.clarity) + equalLoudnessCurve(effects.equalLoudness, listening)
}

/** Equal-loudness contours of ISO 226:2003 (the 2023 revision differs by well under 1 dB here). */
internal object Iso226 {
    private val frequencies = doubleArrayOf(
        20.0, 25.0, 31.5, 40.0, 50.0, 63.0, 80.0, 100.0, 125.0, 160.0, 200.0, 250.0, 315.0, 400.0, 500.0,
        630.0, 800.0, 1_000.0, 1_250.0, 1_600.0, 2_000.0, 2_500.0, 3_150.0, 4_000.0, 5_000.0, 6_300.0,
        8_000.0, 10_000.0, 12_500.0
    )
    private val af = doubleArrayOf(
        0.532, 0.506, 0.480, 0.455, 0.432, 0.409, 0.387, 0.367, 0.349, 0.330, 0.315, 0.301, 0.288, 0.276,
        0.267, 0.259, 0.253, 0.250, 0.246, 0.244, 0.243, 0.243, 0.243, 0.242, 0.242, 0.245, 0.254, 0.271, 0.301
    )
    private val lu = doubleArrayOf(
        -31.6, -27.2, -23.0, -19.1, -15.9, -13.0, -10.3, -8.1, -6.2, -4.5, -3.1, -2.0, -1.1, -0.4, 0.0, 0.3,
        0.5, 0.0, -2.7, -4.1, -1.0, 1.7, 2.5, 1.2, -2.1, -7.1, -11.2, -10.7, -3.1
    )
    private val tf = doubleArrayOf(
        78.5, 68.7, 59.5, 51.1, 44.0, 37.5, 31.5, 26.5, 22.1, 17.9, 14.4, 11.4, 8.6, 6.2, 4.4, 3.0, 2.2,
        2.4, 3.5, 1.7, -1.3, -4.2, -6.0, -5.4, -1.5, 6.0, 12.6, 13.9, 12.3
    )

    const val ONE_KHZ_INDEX = 17

    /** Sound pressure level in dB that sounds as loud as [phon] at the table frequency [index]. */
    @Suppress("MagicNumber") // The constants of the formula in ISO 226, section 4.1.
    fun level(phon: Double, index: Int): Double {
        val a = 4.47e-3 * (10.0.pow(0.025 * phon) - 1.15) +
            (0.4 * 10.0.pow((tf[index] + lu[index]) / 10.0 - 9.0)).pow(af[index])
        return 10.0 / af[index] * log10(a) - lu[index] + 94.0
    }

    /** The contour as a curve: straight lines between table points, held beyond the ends. */
    fun contour(phon: Double): Response =
        graphicCurve(frequencies.indices.map { EqNode(frequencies[it], level(phon, it)) })
}
