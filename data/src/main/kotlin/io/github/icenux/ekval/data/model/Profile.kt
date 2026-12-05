package io.github.icenux.ekval.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One point of an EQ curve: the curve passes through [gainDb] at [frequencyHz]. */
@Serializable
data class EqNode(val frequencyHz: Double, val gainDb: Double)

/** The user's own sound (post-EQ). When [linked], [left] applies to both channels. */
@Serializable
data class PostEq(
    val linked: Boolean = true,
    val left: List<EqNode> = emptyList(),
    val right: List<EqNode> = emptyList()
) {
    fun nodesFor(channel: Channel): List<EqNode> = if (linked || channel == Channel.LEFT) left else right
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

/** Gain before the EQ. With [automatic] the app computes the reduction, otherwise [manualDb] applies. */
@Serializable
data class Attenuator(val automatic: Boolean = true, val manualDb: Double = 0.0)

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
    val balance: Double = 0.0
)
