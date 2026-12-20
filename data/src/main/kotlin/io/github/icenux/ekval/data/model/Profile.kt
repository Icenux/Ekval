package io.github.icenux.ekval.data.model

import kotlin.math.ln
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One point of an EQ curve: the curve passes through [gainDb] at [frequencyHz]. */
@Serializable
data class EqNode(val frequencyHz: Double, val gainDb: Double)

/**
 * The user's own sound (post-EQ): a graphic EQ with a fixed set of [bands]. When [linked],
 * [left] applies to both channels.
 *
 * The points are stored as they were set. The bands read their gains from them, so points from
 * another band set (or from older versions, where points could sit anywhere) are carried over
 * by following the same curve; nothing is lost until a band is moved.
 */
@Serializable
data class PostEq(
    val linked: Boolean = true,
    val bands: BandSet = BandSet.TEN,
    val left: List<EqNode> = emptyList(),
    val right: List<EqNode> = emptyList()
) {
    fun nodesFor(channel: Channel): List<EqNode> = if (linked || channel == Channel.LEFT) left else right

    /** The gain of every band of [bands] on [channel]. */
    fun gainsFor(channel: Channel): List<Double> = nodesFor(channel).let { nodes ->
        bands.frequencies.map { gainAt(nodes, it) }
    }

    /** One point per band at its centre frequency: what the effect plays. */
    fun bandNodesFor(channel: Channel): List<EqNode> =
        bands.frequencies.zip(gainsFor(channel)) { frequency, gain -> EqNode(frequency, gain) }

    /** Sets the gain of band [index] on [channel]; the other bands keep what they show. */
    fun withBandGain(channel: Channel, index: Int, gainDb: Double): PostEq {
        val gains = gainsFor(channel).toMutableList().also { it[index] = gainDb }
        val nodes = bands.frequencies.zip(gains) { frequency, gain -> EqNode(frequency, gain) }
        return when {
            linked || channel == Channel.LEFT -> copy(left = nodes)
            else -> copy(right = nodes)
        }
    }

    /** Every band of both channels back to 0 dB. */
    fun flattened(): PostEq = copy(left = emptyList(), right = emptyList())

    companion object {
        /** A band is raised or lowered by at most this much, in the editor and in what plays. */
        const val MAX_GAIN_DB = 12.0

        private const val EDGE_LOW_HZ = 20.0
        private const val EDGE_HIGH_HZ = 20_000.0

        /**
         * The gain of [nodes] at [frequencyHz]: straight lines between points on a logarithmic
         * axis, returning to 0 dB at the edges of the audible range like the played curve.
         */
        fun gainAt(nodes: List<EqNode>, frequencyHz: Double): Double {
            if (nodes.isEmpty()) return 0.0
            val points = sortedMapOf<Double, Double>()
            nodes.forEach { points[it.frequencyHz.coerceIn(EDGE_LOW_HZ, EDGE_HIGH_HZ)] = it.gainDb }
            if (points.firstKey() > EDGE_LOW_HZ) points[EDGE_LOW_HZ] = 0.0
            if (points.lastKey() < EDGE_HIGH_HZ) points[EDGE_HIGH_HZ] = 0.0
            val f = frequencyHz.coerceIn(EDGE_LOW_HZ, EDGE_HIGH_HZ)
            points[f]?.let { return it }
            val below = points.headMap(f).lastKey()
            val above = points.tailMap(f).firstKey()
            val t = ln(f / below) / ln(above / below)
            return points.getValue(below) + (points.getValue(above) - points.getValue(below)) * t
        }
    }
}

/**
 * The standard band sets of graphic equalisers (ISO 266 preferred frequencies): every two
 * octaves, every octave, every two thirds and every third of an octave.
 */
@Serializable
enum class BandSet(val frequencies: List<Double>) {
    @SerialName("5")
    FIVE(listOf(63.0, 250.0, 1_000.0, 4_000.0, 16_000.0)),

    @SerialName("10")
    TEN(listOf(31.5, 63.0, 125.0, 250.0, 500.0, 1_000.0, 2_000.0, 4_000.0, 8_000.0, 16_000.0)),

    @SerialName("15")
    FIFTEEN(
        listOf(
            25.0, 40.0, 63.0, 100.0, 160.0, 250.0, 400.0, 630.0,
            1_000.0, 1_600.0, 2_500.0, 4_000.0, 6_300.0, 10_000.0, 16_000.0
        )
    ),

    @SerialName("31")
    THIRTY_ONE(
        listOf(
            20.0, 25.0, 31.5, 40.0, 50.0, 63.0, 80.0, 100.0, 125.0, 160.0, 200.0, 250.0, 315.0, 400.0,
            500.0, 630.0, 800.0, 1_000.0, 1_250.0, 1_600.0, 2_000.0, 2_500.0, 3_150.0, 4_000.0, 5_000.0,
            6_300.0, 8_000.0, 10_000.0, 12_500.0, 16_000.0, 20_000.0
        )
    );

    val count: Int get() = frequencies.size
}

enum class Channel { LEFT, RIGHT }

/** Filter types used by AutoEq ParametricEQ files. */
@Serializable
enum class FilterType {
    @SerialName("PK")
    PEAKING,

    @SerialName("LSC")
    LOW_SHELF,

    @SerialName("HSC")
    HIGH_SHELF
}

@Serializable
data class ParametricFilter(val type: FilterType, val frequencyHz: Double, val gainDb: Double, val q: Double)

/** Where a headphone correction comes from; kept in its original form so it can be resampled. */
@Serializable
sealed interface CorrectionSource {
    /** AutoEq GraphicEQ: points joined by straight lines on a logarithmic frequency axis. */
    @Serializable
    @SerialName("graphic")
    data class Graphic(val points: List<EqNode>) : CorrectionSource

    /** AutoEq ParametricEQ: a cascade of filters. The file's preamp is not kept. */
    @Serializable
    @SerialName("parametric")
    data class Parametric(val filters: List<ParametricFilter>) : CorrectionSource
}

/** Headphone correction (pre-EQ). */
@Serializable
data class Correction(val name: String, val source: CorrectionSource, val enabled: Boolean = true)

/**
 * Gain before the EQ. Off, it leaves the sound at 0 dB. On, with [automatic] the app computes the
 * reduction, otherwise [manualDb] applies.
 */
@Serializable
data class Attenuator(val automatic: Boolean = true, val manualDb: Double = 0.0, val enabled: Boolean = true)

@Serializable
data class Limiter(
    val enabled: Boolean = true,
    val thresholdDb: Double = -1.0,
    val attackMs: Double = 1.0,
    val releaseMs: Double = 60.0
)

/** Everything that shapes the sound of one output type. */
@Serializable
data class Profile(
    val correction: Correction? = null,
    val postEq: PostEq = PostEq(),
    val attenuator: Attenuator = Attenuator(),
    val limiter: Limiter = Limiter(),
    /** Left/right balance from -1 (left only) through 0 (centre) to 1 (right only). */
    val balance: Double = 0.0,
    val effects: Effects = Effects()
)
