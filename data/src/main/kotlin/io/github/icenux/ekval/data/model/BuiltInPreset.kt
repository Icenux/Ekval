package io.github.icenux.ekval.data.model

/**
 * The presets that come with the app. They shape only the post-EQ, so loading one keeps the
 * headphone correction, attenuator, limiter and effects of the output. They cannot be changed.
 */
enum class BuiltInPreset(val id: String, private val gainsDb: List<Double>) {
    FLAT("builtin:flat", List(BandSet.TEN.count) { 0.0 }),

    /** Lifts the bass shelf-like, fading out by 500 Hz. */
    BASS("builtin:bass", listOf(6.0, 5.0, 4.0, 2.0, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0)),

    /** The mirror of [BASS]: brighter from 2 kHz up. */
    TREBLE("builtin:treble", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 2.0, 4.0, 5.0, 6.0)),

    /** Less rumble, more presence where voices carry (1–4 kHz). */
    VOCAL("builtin:vocal", listOf(-2.0, -2.0, -1.0, 0.0, 1.5, 3.0, 3.5, 2.5, 0.5, 0.0));

    val postEq: PostEq
        get() = PostEq(bands = BandSet.TEN, left = BandSet.TEN.frequencies.zip(gainsDb) { f, g -> EqNode(f, g) })

    /** The profile of an output after loading this preset onto [current]: only the post-EQ changes. */
    fun appliedTo(current: Profile): Profile = current.copy(postEq = postEq)
}
