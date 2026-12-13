package io.github.icenux.ekval.data.model

/**
 * The presets that come with the app. They shape only the post-EQ, so loading one keeps the
 * attenuator, limiter and effects of the output (Night also turns on the compressor's
 * night mode). They cannot be changed.
 */
enum class BuiltInPreset(val id: String, private val gainsDb: List<Double>) {
    FLAT("builtin:flat", List(BandSet.TEN.count) { 0.0 }),

    /** Lifts the bass shelf-like, fading out by 500 Hz. */
    BASS("builtin:bass", listOf(6.0, 5.0, 4.0, 2.0, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0)),

    /** The mirror of [BASS]: brighter from 2 kHz up. */
    TREBLE("builtin:treble", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 2.0, 4.0, 5.0, 6.0)),

    /** Less rumble, more presence where voices carry (1–4 kHz). */
    VOCAL("builtin:vocal", listOf(-2.0, -2.0, -1.0, 0.0, 1.5, 3.0, 3.5, 2.5, 0.5, 0.0)),

    /** Flat EQ with the night mode of the compressor: quiet listening without loud peaks. */
    NIGHT("builtin:night", List(BandSet.TEN.count) { 0.0 });

    val postEq: PostEq
        get() = PostEq(bands = BandSet.TEN, left = BandSet.TEN.frequencies.zip(gainsDb) { f, g -> EqNode(f, g) })

    /** The profile of an output after loading this preset: the post-EQ, and for [NIGHT] the compressor. */
    fun appliedTo(current: Profile): Profile = when (this) {
        NIGHT -> current.copy(
            postEq = postEq,
            effects = current.effects.copy(
                compressor = current.effects.compressor.copy(enabled = true, preset = CompressorPreset.NIGHT)
            )
        )

        else -> current.copy(postEq = postEq)
    }
}
