package io.github.icenux.ekval.data.model

import kotlinx.serialization.Serializable

/** Every effect besides the EQ, the preamp and the balance. Each one is off until the user turns it on. */
@Serializable
data class Effects(
    val compressor: Compressor = Compressor(),
    val dynamicEq: DynamicEq = DynamicEq(),
    val bassTuner: BassTuner = BassTuner(),
    val equalLoudness: EqualLoudness = EqualLoudness(),
    val bassBoost: BassBoost = BassBoost(),
    val loudness: Loudness = Loudness(),
    val clarity: Clarity = Clarity(),
    val reverb: Reverb = Reverb(),
    val virtualizer: Virtualizer = Virtualizer()
) {
    /** Some effect needs the band compressor of the platform effect. */
    val usesCompressor: Boolean
        get() = compressor.enabled ||
            (dynamicEq.enabled && dynamicEq.bands.isNotEmpty()) ||
            (bassTuner.enabled && bassTuner.type != BassType.NATURAL)
}

/** Treble shelf (the OZone+ mode of ViPER Clarity); the frequency is fixed. */
@Serializable
data class Clarity(val enabled: Boolean = false, val gainDb: Double = 3.0) {
    companion object {
        const val FREQUENCY_HZ = 8_250.0
        const val MAX_GAIN_DB = 12.0
    }
}

/** How the Bass Tuner treats the bass besides its level. */
@Serializable
enum class BassType {
    /** Only the level changes. */
    NATURAL,

    /** The attack of a note stands out: the compressor lets the start through and holds the rest. */
    TRANSIENT,

    /** The decay of a note stands out: the compressor catches the attack and lets the tail ring. */
    SUSTAIN
}

/**
 * Bass below [cutoffHz]: [gainDb] goes in before the compressor, [postGainDb] after it.
 */
@Serializable
data class BassTuner(
    val enabled: Boolean = false,
    val type: BassType = BassType.NATURAL,
    val cutoffHz: Double = 80.0,
    val gainDb: Double = 2.0,
    val postGainDb: Double = 0.0
) {
    companion object {
        const val MIN_CUTOFF_HZ = 30.0
        const val MAX_CUTOFF_HZ = 250.0
        const val MAX_GAIN_DB = 12.0
    }
}

/** The bass boost built into Android; [strength] in percent. */
@Serializable
data class BassBoost(val enabled: Boolean = false, val strength: Int = 50)

/** The loudness enhancer built into Android: a gain that raises quiet parts more than loud ones. */
@Serializable
data class Loudness(val enabled: Boolean = false, val gainDb: Double = 3.0) {
    companion object {
        const val MAX_GAIN_DB = 10.0
    }
}

/** The virtualizer built into Android; [strength] in percent. */
@Serializable
data class Virtualizer(val enabled: Boolean = false, val strength: Int = 60)

/** The rooms of the reverb built into Android. */
@Serializable
enum class ReverbRoom { SMALL_ROOM, MEDIUM_ROOM, LARGE_ROOM, MEDIUM_HALL, LARGE_HALL, PLATE }

@Serializable
data class Reverb(val enabled: Boolean = false, val room: ReverbRoom = ReverbRoom.SMALL_ROOM)

/**
 * Bass and treble that follow the volume (equal-loudness contours). [referencePercent] is the
 * system volume at which the music sounds right without help; null until the user calibrates
 * this output. Below [thresholdPercent] the correction stops growing.
 */
@Serializable
data class EqualLoudness(
    val enabled: Boolean = false,
    val referencePercent: Int? = null,
    val thresholdPercent: Int = 20
) {
    val calibrated: Boolean get() = referencePercent != null
}

/** The ready-made settings of the compressor; [CUSTOM] plays the bands of the advanced mode. */
@Serializable
enum class CompressorPreset { NIGHT, LOUD, LEVEL, CUSTOM }

/** One band of the compressor as the platform effect takes it. */
@Serializable
@Suppress("MagicNumber") // The starting values of a new band.
data class CompressorBand(
    val thresholdDb: Double = -24.0,
    val ratio: Double = 3.0,
    val attackMs: Double = 10.0,
    val releaseMs: Double = 120.0,
    val kneeDb: Double = 6.0,
    val preGainDb: Double = 0.0,
    val makeupDb: Double = 0.0
)

/**
 * The band compressor. [strength] in percent scales the presets; [bands] are the four bands of
 * the advanced mode, split at [CROSSOVERS_HZ].
 */
@Serializable
data class Compressor(
    val enabled: Boolean = false,
    val preset: CompressorPreset = CompressorPreset.NIGHT,
    val strength: Int = 60,
    val bands: List<CompressorBand> = List(BAND_COUNT) { CompressorBand() }
) {
    companion object {
        const val BAND_COUNT = 4

        /** The upper edge of each band but the last, which reaches the end of the audible range. */
        val CROSSOVERS_HZ = listOf(150.0, 800.0, 4_000.0)
    }
}

/** A band that lowers its frequencies only while they are louder than [thresholdDb]. */
@Serializable
@Suppress("MagicNumber") // The starting values of a new band.
data class DynamicBand(
    val frequencyHz: Double = 1_000.0,
    val thresholdDb: Double = -28.0,
    val gainDb: Double = -4.0,
    val attackMs: Double = 15.0,
    val releaseMs: Double = 150.0
)

/**
 * The dynamic EQ. The platform's band compressor can only lower a band above its threshold, so
 * [DynamicBand.gainDb] is never positive.
 */
@Serializable
data class DynamicEq(val enabled: Boolean = false, val bands: List<DynamicBand> = listOf(DynamicBand())) {
    companion object {
        const val MAX_BANDS = 4
    }
}
