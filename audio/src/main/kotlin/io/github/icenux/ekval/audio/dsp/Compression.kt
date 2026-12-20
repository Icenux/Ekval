package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.BassTuner
import io.github.icenux.ekval.data.model.BassType
import io.github.icenux.ekval.data.model.Compressor
import io.github.icenux.ekval.data.model.CompressorBand
import io.github.icenux.ekval.data.model.CompressorPreset
import io.github.icenux.ekval.data.model.DynamicBand
import io.github.icenux.ekval.data.model.DynamicEq
import io.github.icenux.ekval.data.model.Effects
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/** The number of compressor bands the effect is created with whenever an effect needs them. */
const val MBC_BANDS = 16

/** What a band does when no effect claims it: nothing. */
private val PASS = CompressorBand(thresholdDb = 0.0, ratio = 1.0, attackMs = 1.0, releaseMs = 60.0, kneeDb = 0.0)

private const val PERCENT = 100.0

/**
 * The settings of a compressor preset at [strength] percent. The make-up gain brings back about
 * half of what the compressor takes from a signal at 0 dBFS, so the result is denser, not quieter.
 */
@Suppress("MagicNumber") // The tuning of the presets: threshold, ratio, attack, release, knee.
fun presetBand(preset: CompressorPreset, strength: Int): CompressorBand {
    val s = (strength / PERCENT).coerceIn(0.0, 1.0)
    val band = when (preset) {
        CompressorPreset.NIGHT -> CompressorBand(-10 - 30 * s, 1 + 5 * s, 5.0, 150.0, 6.0)
        CompressorPreset.LOUD -> CompressorBand(-6 - 24 * s, 1 + 3 * s, 10.0, 80.0, 6.0)
        CompressorPreset.LEVEL -> CompressorBand(-20 - 20 * s, 2 + 8 * s, 20.0, 500.0, 10.0)
        CompressorPreset.CUSTOM -> return CompressorBand()
    }
    val makeup = -band.thresholdDb * (1 - 1 / band.ratio) * MAKEUP_SHARE.getValue(preset)
    return band.copy(makeupDb = makeup)
}

private val MAKEUP_SHARE = mapOf(
    CompressorPreset.NIGHT to 0.5,
    CompressorPreset.LOUD to 0.35,
    CompressorPreset.LEVEL to 0.3
)

/** The four bands the compressor plays. */
fun compressorBands(compressor: Compressor): List<CompressorBand> = if (compressor.preset == CompressorPreset.CUSTOM) {
    List(Compressor.BAND_COUNT) { compressor.bands.getOrElse(it) { CompressorBand() } }
} else {
    List(Compressor.BAND_COUNT) { presetBand(compressor.preset, compressor.strength) }
}

/** This far above the threshold a dynamic band cuts by its set gain. */
private const val DYNAMIC_RANGE_DB = 12.0

/** The steepest ratio: a dynamic band at full cut, nearly a limiter. */
private const val STEEPEST_RATIO = 50.0

/**
 * A dynamic EQ band as a plain compressor band. Its ratio makes it cut by |gain| when the signal
 * is [DYNAMIC_RANGE_DB] above the threshold; louder signals are cut further, in proportion, because
 * the platform's band compressor has no way to stop at a set cut.
 */
fun dynamicBand(band: DynamicBand): CompressorBand {
    val cut = abs(band.gainDb.coerceAtMost(0.0)).coerceAtMost(DYNAMIC_RANGE_DB)
    val ratio = if (cut >=
        DYNAMIC_RANGE_DB
    ) {
        STEEPEST_RATIO
    } else {
        (1 / (1 - cut / DYNAMIC_RANGE_DB)).coerceAtMost(STEEPEST_RATIO)
    }
    return CompressorBand(band.thresholdDb, ratio, band.attackMs, band.releaseMs, kneeDb = 2.0)
}

/** The compressor behind the Bass Tuner types; null for Natural, which only changes the level. */
@Suppress("MagicNumber") // The tuning of the types: threshold, ratio, attack, release, knee.
fun bassBand(type: BassType): CompressorBand? = when (type) {
    BassType.NATURAL -> null

    // A slow attack lets the start of a note through and holds down what follows.
    BassType.TRANSIENT -> CompressorBand(-24.0, 3.0, 30.0, 100.0, 6.0)

    // A fast attack catches the start, a long release lets the tail ring at full level.
    BassType.SUSTAIN -> CompressorBand(-30.0, 4.0, 1.0, 300.0, 6.0, makeupDb = 6.0)
}

/** A dynamic band covers one octave around its frequency. */
private val HALF_OCTAVE = sqrt(2.0)

private data class Region(val lowHz: Double, val highHz: Double, val band: CompressorBand)

/**
 * The band compressor for [effects]: empty when no effect needs it. Effects claim frequency
 * ranges; where they overlap the dynamic EQ wins over the Bass Tuner, which wins over the
 * compressor. The bands are always [MBC_BANDS], so moving a band does not recreate the effect.
 */
fun composeMbc(effects: Effects): List<MbcBandConfig> {
    if (!effects.usesCompressor) return emptyList()
    val regions = buildList {
        if (effects.dynamicEq.enabled) {
            effects.dynamicEq.bands.take(DynamicEq.MAX_BANDS).forEach {
                val hz = it.frequencyHz.within(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ, MIN_FREQUENCY_HZ)
                add(Region(hz / HALF_OCTAVE, hz * HALF_OCTAVE, dynamicBand(it)))
            }
        }
        if (effects.bassTuner.enabled) {
            val cutoff = effects.bassTuner.cutoffHz.within(
                BassTuner.MIN_CUTOFF_HZ,
                BassTuner.MAX_CUTOFF_HZ,
                BassTuner.MIN_CUTOFF_HZ
            )
            bassBand(effects.bassTuner.type)?.let { add(Region(MIN_FREQUENCY_HZ, cutoff, it)) }
        }
        if (effects.compressor.enabled) {
            val edges = listOf(MIN_FREQUENCY_HZ) + Compressor.CROSSOVERS_HZ + MAX_FREQUENCY_HZ
            compressorBands(effects.compressor).forEachIndexed { i, band -> add(Region(edges[i], edges[i + 1], band)) }
        }
    }
    val edges = (regions.flatMap { listOf(it.lowHz, it.highHz) } + MAX_FREQUENCY_HZ)
        .map { it.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ) }
        .filter { it > MIN_FREQUENCY_HZ }
        .distinct()
        .sorted()
        .toMutableList()
    splitUntilFull(edges)
    var low = MIN_FREQUENCY_HZ
    return edges.take(MBC_BANDS).map { high ->
        val middle = sqrt(low * high)
        low = high
        val band = (regions.firstOrNull { middle >= it.lowHz && middle < it.highHz }?.band ?: PASS).safe()
        MbcBandConfig(
            cutoffHz = high.toFloat(),
            attackMs = band.attackMs.toFloat(),
            releaseMs = band.releaseMs.toFloat(),
            ratio = band.ratio.toFloat(),
            thresholdDb = band.thresholdDb.toFloat(),
            kneeDb = band.kneeDb.toFloat(),
            preGainDb = band.preGainDb.toFloat(),
            postGainDb = band.makeupDb.toFloat()
        )
    }
}

/** Splits the widest band (on a logarithmic axis) until there are [MBC_BANDS]; each half keeps its settings. */
private fun splitUntilFull(edges: MutableList<Double>) {
    while (edges.size < MBC_BANDS) {
        var widest = 0
        var widestSpan = 0.0
        var low = MIN_FREQUENCY_HZ
        edges.forEachIndexed { i, high ->
            val span = ln(high / low)
            if (span > widestSpan) {
                widest = i
                widestSpan = span
            }
            low = high
        }
        val lowEdge = if (widest == 0) MIN_FREQUENCY_HZ else edges[widest - 1]
        edges.add(widest, sqrt(lowEdge * edges[widest]))
    }
}

/** The limits of every band setting, the same as the controls offer. Imported presets can hold anything. */
object BandLimits {
    const val MIN_THRESHOLD_DB = -60.0

    /** The steepest ratio the controls offer; the dynamic EQ may go further. */
    const val MAX_RATIO = 20.0
    const val MIN_ATTACK_MS = 0.1
    const val MAX_ATTACK_MS = 200.0
    const val MIN_RELEASE_MS = 10.0
    const val MAX_RELEASE_MS = 2_000.0
    const val MAX_KNEE_DB = 24.0
    const val MAX_GAIN_DB = 12.0
}

private fun Double.within(min: Double, max: Double, fallback: Double): Double =
    if (isFinite()) coerceIn(min, max) else fallback

/** [this] with every value inside [BandLimits]; a value that is not a number becomes harmless. */
fun CompressorBand.safe(): CompressorBand = CompressorBand(
    thresholdDb = thresholdDb.within(BandLimits.MIN_THRESHOLD_DB, 0.0, 0.0),
    ratio = ratio.within(1.0, STEEPEST_RATIO, 1.0),
    attackMs = attackMs.within(BandLimits.MIN_ATTACK_MS, BandLimits.MAX_ATTACK_MS, BandLimits.MIN_ATTACK_MS),
    releaseMs = releaseMs.within(BandLimits.MIN_RELEASE_MS, BandLimits.MAX_RELEASE_MS, BandLimits.MIN_RELEASE_MS),
    kneeDb = kneeDb.within(0.0, BandLimits.MAX_KNEE_DB, 0.0),
    preGainDb = preGainDb.within(-BandLimits.MAX_GAIN_DB, BandLimits.MAX_GAIN_DB, 0.0),
    makeupDb = makeupDb.within(-BandLimits.MAX_GAIN_DB, BandLimits.MAX_GAIN_DB, 0.0)
)

/**
 * The output level of a compressor band for an input level, both in dBFS, with a soft knee:
 * what the transfer graph of the advanced mode draws.
 */
fun compressedLevel(band: CompressorBand, inputDb: Double): Double {
    val input = inputDb + band.preGainDb
    val over = input - band.thresholdDb
    val knee = band.kneeDb
    val slope = 1 / band.ratio.coerceAtLeast(1.0)
    val output = when {
        knee > 0 && abs(over) <= knee / 2 -> input + (slope - 1) * (over + knee / 2) * (over + knee / 2) / (2 * knee)
        over > 0 -> band.thresholdDb + over * slope
        else -> input
    }
    return output + band.makeupDb
}
