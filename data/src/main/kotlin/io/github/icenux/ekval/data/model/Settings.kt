package io.github.icenux.ekval.data.model

import kotlinx.serialization.Serializable

/** The kinds of audio output the app keeps a separate profile for. */
@Serializable
enum class OutputType { SPEAKER, WIRED, USB, BLUETOOTH }

@Serializable
enum class ThemeChoice { SYSTEM, LIGHT, AMOLED, SAHARA, AQUA }

/** How the effect reaches the sound of other apps. */
@Serializable
enum class AttachMode {
    /** One effect per playback session announced by the playing app. */
    SESSIONS,

    /** One effect on the global output mix. */
    GLOBAL
}

/**
 * The trade-off between precision in the bass and delay: the effect works on blocks, and a
 * longer block resolves low frequencies better but delays the sound by about its length.
 */
@Serializable
enum class Resolution(val frameDurationMs: Float) {
    LOW_DELAY(20f),
    BALANCED(40f),
    PRECISE(80f),
    MOST_PRECISE(160f)
}

/**
 * A named, reusable copy of a profile. [includesEffects] says whether loading it also sets the
 * effects (today the balance); otherwise the output keeps its own.
 */
@Serializable
data class Preset(val id: String, val name: String, val profile: Profile, val includesEffects: Boolean = true) {
    /** The profile of an output after loading this preset onto [current]. */
    fun appliedTo(current: Profile): Profile = if (includesEffects) profile else profile.copy(balance = current.balance)

    /** Loading would replace a headphone correction that differs from the one in [current]. */
    fun changesCorrection(current: Profile): Boolean = profile.correction != current.correction
}

/** Everything the app remembers. */
@Serializable
data class Settings(
    val schemaVersion: Int = CURRENT_SCHEMA,
    /** The main switch of the effect. */
    val enabled: Boolean = false,
    val profiles: Map<OutputType, Profile> = emptyMap(),
    val presets: List<Preset> = emptyList(),
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val startOnBoot: Boolean = true,
    val attachMode: AttachMode = AttachMode.SESSIONS,
    val resolution: Resolution = Resolution.BALANCED,
    /** The app has explained and asked for the notification permission once; it does not nag again. */
    val notificationsAsked: Boolean = false
) {
    /** The profile of [output]; an output that was never set up plays without effect. */
    fun profileFor(output: OutputType): Profile = profiles[output] ?: Profile()

    fun withProfile(output: OutputType, profile: Profile): Settings = copy(profiles = profiles + (output to profile))

    companion object {
        const val CURRENT_SCHEMA = 1
    }
}
