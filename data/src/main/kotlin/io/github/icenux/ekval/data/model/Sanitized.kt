package io.github.icenux.ekval.data.model

/*
 * Profiles also come from files the user picks and from a sync server, so they may hold anything
 * JSON can carry. These functions bring such a profile back to values the app could have set:
 * no number that is not finite and no band beyond the editor's range.
 */

private fun Double.finiteOr(fallback: Double): Double = if (isFinite()) this else fallback

/** The points with a finite frequency, each gain finite and within [PostEq.MAX_GAIN_DB]. */
private fun List<EqNode>.sanitized(): List<EqNode> = filter { it.frequencyHz.isFinite() }.map {
    EqNode(it.frequencyHz, it.gainDb.finiteOr(0.0).coerceIn(-PostEq.MAX_GAIN_DB, PostEq.MAX_GAIN_DB))
}

fun PostEq.sanitized(): PostEq = copy(left = left.sanitized(), right = right.sanitized())

private fun Correction.sanitized(): Correction = copy(
    source = when (source) {
        is CorrectionSource.Graphic -> CorrectionSource.Graphic(
            source.points.filter { it.frequencyHz.isFinite() && it.gainDb.isFinite() }
        )

        is CorrectionSource.Parametric -> CorrectionSource.Parametric(
            source.filters.filter { it.frequencyHz.isFinite() && it.gainDb.isFinite() && it.q.isFinite() }
        )
    }
)

private fun Limiter.sanitized(): Limiter {
    val default = Limiter()
    return copy(
        thresholdDb = thresholdDb.finiteOr(default.thresholdDb),
        attackMs = attackMs.finiteOr(default.attackMs),
        releaseMs = releaseMs.finiteOr(default.releaseMs)
    )
}

private fun CompressorBand.sanitized(): CompressorBand {
    val default = CompressorBand()
    return CompressorBand(
        thresholdDb = thresholdDb.finiteOr(default.thresholdDb),
        ratio = ratio.finiteOr(default.ratio),
        attackMs = attackMs.finiteOr(default.attackMs),
        releaseMs = releaseMs.finiteOr(default.releaseMs),
        kneeDb = kneeDb.finiteOr(default.kneeDb),
        preGainDb = preGainDb.finiteOr(default.preGainDb),
        makeupDb = makeupDb.finiteOr(default.makeupDb)
    )
}

private fun DynamicBand.sanitized(): DynamicBand {
    val default = DynamicBand()
    return DynamicBand(
        frequencyHz = frequencyHz.finiteOr(default.frequencyHz),
        thresholdDb = thresholdDb.finiteOr(default.thresholdDb),
        gainDb = gainDb.finiteOr(default.gainDb),
        attackMs = attackMs.finiteOr(default.attackMs),
        releaseMs = releaseMs.finiteOr(default.releaseMs)
    )
}

private fun Effects.sanitized(): Effects {
    val bassDefault = BassTuner()
    return copy(
        compressor = compressor.copy(bands = compressor.bands.map { it.sanitized() }),
        dynamicEq = dynamicEq.copy(bands = dynamicEq.bands.map { it.sanitized() }),
        bassTuner = bassTuner.copy(
            cutoffHz = bassTuner.cutoffHz.finiteOr(bassDefault.cutoffHz),
            gainDb = bassTuner.gainDb.finiteOr(bassDefault.gainDb),
            postGainDb = bassTuner.postGainDb.finiteOr(bassDefault.postGainDb)
        ),
        loudness = loudness.copy(gainDb = loudness.gainDb.finiteOr(Loudness().gainDb)),
        clarity = clarity.copy(gainDb = clarity.gainDb.finiteOr(Clarity().gainDb))
    )
}

/** This profile with every number finite and every EQ band within [PostEq.MAX_GAIN_DB]. */
fun Profile.sanitized(): Profile = copy(
    correction = correction?.sanitized(),
    postEq = postEq.sanitized(),
    attenuator = attenuator.copy(manualDb = attenuator.manualDb.finiteOr(0.0)),
    limiter = limiter.sanitized(),
    balance = balance.finiteOr(0.0).coerceIn(-1.0, 1.0),
    effects = effects.sanitized()
)

fun Preset.sanitized(): Preset = copy(profile = profile.sanitized())

/** Every profile and preset of these settings, [Profile.sanitized]. */
fun Settings.sanitized(): Settings = copy(
    profiles = profiles.mapValues { it.value.sanitized() },
    devices = devices.mapValues { it.value.copy(profile = it.value.profile.sanitized()) },
    presets = presets.map { it.sanitized() }
)
