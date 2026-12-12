package io.github.icenux.ekval.ui.eq

import io.github.icenux.ekval.audio.dsp.MAX_FREQUENCY_HZ
import io.github.icenux.ekval.audio.dsp.MIN_FREQUENCY_HZ
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.PostEq
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** The two stages of the EQ: headphone correction and the user's own sound. */
enum class Stage { PRE, POST }

/** Limits of the EQ editor. */
object EqLimits {
    /**
     * Most bands the user can add per channel. The platform effect has no fixed limit (the curve
     * is sampled into its own bands), so this keeps the editor usable rather than protecting it.
     */
    const val MAX_NODES = 16
    const val MAX_GAIN_DB = 12.0
    const val NEW_NODE_HZ = 1000.0
    private const val SIGNIFICANT_DIGITS = 3
    private const val GAIN_STEPS_PER_DB = 10.0

    /** Frequencies are kept to three significant digits: 1.23 kHz, 98.7 Hz. */
    fun roundFrequency(hz: Double): Double {
        val clamped = hz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
        val scale = 10.0.pow(floor(log10(clamped)) - (SIGNIFICANT_DIGITS - 1))
        return ((clamped / scale).roundToLong() * scale).coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ)
    }

    /** Gains are kept to a tenth of a decibel within the editor's range. */
    fun roundGain(db: Double): Double =
        ((db * GAIN_STEPS_PER_DB).roundToLong() / GAIN_STEPS_PER_DB).coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)
}

private val logSpan = ln(MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ)

/** Position of [hz] on the logarithmic frequency axis, 0 at 20 Hz and 1 at 20 kHz. */
fun frequencyToFraction(hz: Double): Float =
    (ln(hz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ) / MIN_FREQUENCY_HZ) / logSpan).toFloat()

/** The frequency at [fraction] of the logarithmic axis. */
fun fractionToFrequency(fraction: Float): Double =
    MIN_FREQUENCY_HZ * (MAX_FREQUENCY_HZ / MIN_FREQUENCY_HZ).pow(fraction.coerceIn(0f, 1f).toDouble())

/** Nodes after an edit, sorted by frequency, and the index the edited node ended up at (-1 for none). */
data class NodeEdit(val nodes: List<EqNode>, val selected: Int)

private fun List<EqNode>.sortedWith(node: EqNode): NodeEdit {
    val sorted = sortedBy { it.frequencyHz }
    return NodeEdit(sorted, sorted.indexOfFirst { it === node })
}

/** Adds [node], or returns null when the list is already full. */
fun addNode(nodes: List<EqNode>, node: EqNode): NodeEdit? =
    if (nodes.size >= EqLimits.MAX_NODES) null else (nodes + node).sortedWith(node)

/** Replaces the node at [index]; the list is sorted again, so the node may move. */
fun moveNode(nodes: List<EqNode>, index: Int, node: EqNode): NodeEdit {
    require(index in nodes.indices) { "no node at $index" }
    return nodes.toMutableList().also { it[index] = node }.sortedWith(node)
}

/** Removes the node at [index]; the selection moves to its neighbour. */
fun removeNode(nodes: List<EqNode>, index: Int): NodeEdit {
    require(index in nodes.indices) { "no node at $index" }
    val remaining = nodes.filterIndexed { i, _ -> i != index }
    return NodeEdit(remaining, if (remaining.isEmpty()) -1 else index.coerceAtMost(remaining.lastIndex))
}

/** The post-EQ with [nodes] on [channel]; while linked, both channels share the left list. */
fun PostEq.withNodes(channel: Channel, nodes: List<EqNode>): PostEq =
    if (linked || channel == Channel.LEFT) copy(left = nodes) else copy(right = nodes)

/** Splits the channels; the right channel starts as a copy of the shared curve. */
fun PostEq.unlinked(): PostEq = copy(linked = false, right = left)

/** Joins the channels again; the left channel's curve applies to both. */
fun PostEq.relinked(): PostEq = copy(linked = true, right = emptyList())
