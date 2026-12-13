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
enum class BuiltInKind(internal val type: UUID) {
    BASS_BOOST(AudioEffect.EFFECT_TYPE_BASS_BOOST),
    LOUDNESS(AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER),
    VIRTUALIZER(AudioEffect.EFFECT_TYPE_VIRTUALIZER),
    REVERB(AudioEffect.EFFECT_TYPE_PRESET_REVERB);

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

/** The built-in effects on one audio session. */
interface BuiltInSession {
    /** Creates, sets or releases each effect as [config] says; [active] false turns them all off. */
    fun apply(config: BuiltInConfig, active: Boolean)

    /** The kinds the platform refused on this session. */
    val failed: Set<BuiltInKind>

    fun release()
}

fun interface BuiltInFactory {
    fun create(session: Int): BuiltInSession
}

/** [BuiltInSession] on the platform classes. An effect the platform refuses is left out. */
class PlatformBuiltIns(private val session: Int) : BuiltInSession {
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var virtualizer: Virtualizer? = null
    private var reverb: PresetReverb? = null
    private val refused = HashSet<BuiltInKind>()

    override val failed: Set<BuiltInKind> get() = refused.toSet()

    override fun apply(config: BuiltInConfig, active: Boolean) {
        val wanted = if (active) config else BuiltInConfig()
        bassBoost =
            sync(BuiltInKind.BASS_BOOST, bassBoost, wanted.bassBoostStrength, { BassBoost(PRIORITY, session) }) {
                    effect,
                    strength
                ->
                effect.setStrength(strength)
            }
        loudness = sync(BuiltInKind.LOUDNESS, loudness, wanted.loudnessGainMb, { LoudnessEnhancer(session) }) {
                effect,
                gain
            ->
            effect.setTargetGain(gain)
        }
        virtualizer = sync(
            BuiltInKind.VIRTUALIZER,
            virtualizer,
            wanted.virtualizerStrength,
            { Virtualizer(PRIORITY, session) }
        ) { effect, strength -> effect.setStrength(strength) }
        reverb = sync(BuiltInKind.REVERB, reverb, wanted.reverb, { PresetReverb(PRIORITY, session) }) { effect, room ->
            effect.preset = presetOf(room)
        }
    }

    private fun <E : AudioEffect, V> sync(
        kind: BuiltInKind,
        current: E?,
        value: V?,
        create: () -> E,
        set: (E, V) -> Unit
    ): E? {
        if (value == null) {
            current?.let(::quietRelease)
            refused.remove(kind)
            return null
        }
        @Suppress("TooGenericExceptionCaught", "SwallowedException")
        return try {
            val effect = current ?: create()
            set(effect, value)
            if (!effect.enabled) effect.enabled = true
            refused.remove(kind)
            effect
        } catch (e: RuntimeException) {
            current?.let(::quietRelease)
            refused.add(kind)
            null
        }
    }

    private fun quietRelease(effect: AudioEffect) {
        try {
            effect.release()
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: RuntimeException) {
            // Already gone.
        }
    }

    override fun release() {
        listOfNotNull(bassBoost, loudness, virtualizer, reverb).forEach(::quietRelease)
        bassBoost = null
        loudness = null
        virtualizer = null
        reverb = null
    }

    private companion object {
        const val PRIORITY = 100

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
