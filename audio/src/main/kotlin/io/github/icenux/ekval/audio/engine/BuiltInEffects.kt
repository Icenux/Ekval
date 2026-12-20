package io.github.icenux.ekval.audio.engine

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import io.github.icenux.ekval.audio.dsp.BuiltInConfig
import io.github.icenux.ekval.data.model.ReverbRoom
import java.util.UUID

/** The effects built into Android that the app can use besides its own. */
enum class BuiltInKind {
    BASS_BOOST,
    LOUDNESS,
    VIRTUALIZER,
    REVERB;

    // Read only when asked, so that the enum can be used where the platform classes are stubs.
    internal val type: UUID
        get() = when (this) {
            BASS_BOOST -> AudioEffect.EFFECT_TYPE_BASS_BOOST
            LOUDNESS -> AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER
            VIRTUALIZER -> AudioEffect.EFFECT_TYPE_VIRTUALIZER
            REVERB -> AudioEffect.EFFECT_TYPE_PRESET_REVERB
        }

    companion object {
        /** The kinds this device implements; the others are hidden in the app. */
        fun supported(): Set<BuiltInKind> {
            val types = try {
                AudioEffect.queryEffects().orEmpty().map { it.type }.toSet()
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: RuntimeException) {
                emptySet()
            }
            return entries.filter { it.type in types }.toSet()
        }
    }
}

/** [this] without the kinds outside [kinds]: an effect the device does not have is never created. */
fun BuiltInConfig.restrictedTo(kinds: Set<BuiltInKind>): BuiltInConfig = BuiltInConfig(
    bassBoostStrength = bassBoostStrength.takeIf { BuiltInKind.BASS_BOOST in kinds },
    loudnessGainMb = loudnessGainMb.takeIf { BuiltInKind.LOUDNESS in kinds },
    virtualizerStrength = virtualizerStrength.takeIf { BuiltInKind.VIRTUALIZER in kinds },
    reverb = reverb.takeIf { BuiltInKind.REVERB in kinds }
)

/** The built-in effects on one audio session. */
interface BuiltInSession {
    /**
     * Creates, sets or releases each effect as [config] says; [active] false turns them all off.
     * Only values that changed reach the platform. A kind the platform refused is tried again
     * when its value changes or when [retryRefused] is true. Returns the kinds refused by this
     * call, empty when nothing new was refused.
     */
    fun apply(config: BuiltInConfig, active: Boolean, retryRefused: Boolean): Set<BuiltInKind>

    /** The kinds the platform refused on this session. */
    val failed: Set<BuiltInKind>

    fun release()
}

fun interface BuiltInFactory {
    fun create(session: Int): BuiltInSession
}

/**
 * One built-in effect on one session: created when it is switched on, told only values that
 * changed, released when it is switched off or the platform fails it.
 */
internal class BuiltInSlot<E : Any, V : Any>(
    private val create: () -> E,
    private val set: (E, V) -> Unit,
    private val release: (E) -> Unit
) {
    private var effect: E? = null
    private var sent: V? = null
    private var refusedValue: V? = null

    val refused: Boolean get() = refusedValue != null

    /** Brings the effect to [value], null meaning off; returns true when the platform refused. */
    fun sync(value: V?, retryRefused: Boolean): Boolean {
        if (value == null) {
            drop()
            refusedValue = null
            return false
        }
        val current = effect
        if (current != null && value == sent) return false
        if (current == null && value == refusedValue && !retryRefused) return false
        var created: E? = null
        @Suppress("TooGenericExceptionCaught", "SwallowedException")
        return try {
            val target = current ?: create().also { created = it }
            set(target, value)
            effect = target
            sent = value
            refusedValue = null
            false
        } catch (e: RuntimeException) {
            // A new effect that could not be set is attached all the same: release it too.
            (created ?: current)?.let(release)
            effect = null
            sent = null
            refusedValue = value
            true
        }
    }

    fun drop() {
        effect?.let(release)
        effect = null
        sent = null
    }
}

/** [BuiltInSession] on the platform classes. An effect the platform refuses is left out. */
class PlatformBuiltIns(private val session: Int) : BuiltInSession {
    private val bassBoost = BuiltInSlot({ BassBoost(PRIORITY, session) }, { effect, strength: Short ->
        effect.setStrength(strength)
        switchOn(effect)
    }, ::quietRelease)
    private val loudness = BuiltInSlot({ LoudnessEnhancer(session) }, { effect, gain: Int ->
        effect.setTargetGain(gain)
        switchOn(effect)
    }, ::quietRelease)
    private val virtualizer = BuiltInSlot({ Virtualizer(PRIORITY, session) }, { effect, strength: Short ->
        effect.setStrength(strength)
        switchOn(effect)
    }, ::quietRelease)
    private val reverb = BuiltInSlot({ PresetReverb(PRIORITY, session) }, { effect, room: ReverbRoom ->
        effect.preset = presetOf(room)
        switchOn(effect)
    }, ::quietRelease)

    private val slots: Map<BuiltInKind, BuiltInSlot<*, *>> = mapOf(
        BuiltInKind.BASS_BOOST to bassBoost,
        BuiltInKind.LOUDNESS to loudness,
        BuiltInKind.VIRTUALIZER to virtualizer,
        BuiltInKind.REVERB to reverb
    )

    override val failed: Set<BuiltInKind> get() = slots.filterValues { it.refused }.keys

    override fun apply(config: BuiltInConfig, active: Boolean, retryRefused: Boolean): Set<BuiltInKind> {
        val wanted = if (active) config else BuiltInConfig()
        return buildSet {
            if (bassBoost.sync(wanted.bassBoostStrength, retryRefused)) add(BuiltInKind.BASS_BOOST)
            if (loudness.sync(wanted.loudnessGainMb, retryRefused)) add(BuiltInKind.LOUDNESS)
            if (virtualizer.sync(wanted.virtualizerStrength, retryRefused)) add(BuiltInKind.VIRTUALIZER)
            if (reverb.sync(wanted.reverb, retryRefused)) add(BuiltInKind.REVERB)
        }
    }

    override fun release() {
        slots.values.forEach { it.drop() }
    }

    private companion object {
        const val PRIORITY = 100

        fun switchOn(effect: AudioEffect) {
            if (!effect.enabled) effect.enabled = true
        }

        fun quietRelease(effect: AudioEffect) {
            try {
                effect.release()
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: RuntimeException) {
                // Already gone.
            }
        }

        fun presetOf(room: ReverbRoom): Short = when (room) {
            ReverbRoom.SMALL_ROOM -> PresetReverb.PRESET_SMALLROOM
            ReverbRoom.MEDIUM_ROOM -> PresetReverb.PRESET_MEDIUMROOM
            ReverbRoom.LARGE_ROOM -> PresetReverb.PRESET_LARGEROOM
            ReverbRoom.MEDIUM_HALL -> PresetReverb.PRESET_MEDIUMHALL
            ReverbRoom.LARGE_HALL -> PresetReverb.PRESET_LARGEHALL
            ReverbRoom.PLATE -> PresetReverb.PRESET_PLATE
        }
    }
}
