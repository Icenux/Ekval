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
    postEq = postEq.sanitized(),
    attenuator = attenuator.copy(manualDb = attenuator.manualDb.finiteOr(0.0)),
    limiter = limiter.sanitized(),
    balance = balance.finiteOr(0.0).coerceIn(-1.0, 1.0),
    effects = effects.sanitized()
)

/** This preset with its profile [Profile.sanitized] and its name cut to [Preset.MAX_NAME_LENGTH]. */
fun Preset.sanitized(): Preset = copy(name = name.take(Preset.MAX_NAME_LENGTH), profile = profile.sanitized())

/**
 * Presets of the user's own as a file brings them, reduced to what the app could have saved: each
 * [sanitized], the first of several with the same id, none with the id of a built-in preset, and
 * at most [Preset.MAX_OWN] of them.
 */
fun List<Preset>.sanitizedOwn(): List<Preset> {
    val builtIn = BuiltInPreset.entries.mapTo(HashSet()) { it.id }
    return asSequence()
        .filterNot { it.id in builtIn }
        .distinctBy { it.id }
        .take(Preset.MAX_OWN)
        .map { it.sanitized() }
        .toList()
}

/**
 * Device profiles as a file brings them: only Bluetooth and USB, each name trimmed and cut to
 * [DeviceProfile.MAX_NAME_LENGTH], none without a name, the first of several with the same type
 * and name, at most [DeviceProfile.MAX_FROM_FILE] of them, each profile [Profile.sanitized].
 */
fun List<DeviceProfile>.sanitizedFromFile(): List<DeviceProfile> = asSequence()
    .filter { it.type == OutputType.BLUETOOTH || it.type == OutputType.USB }
    .map { it.copy(name = it.name.trim().take(DeviceProfile.MAX_NAME_LENGTH).trim()) }
    .filter { it.name.isNotEmpty() }
    .distinctBy { it.nameKey }
    .take(DeviceProfile.MAX_FROM_FILE)
    .map { it.copy(profile = it.profile.sanitized()) }
    .toList()

/** Every profile and preset of these settings, [Profile.sanitized]. */
fun Settings.sanitized(): Settings = copy(
    profiles = profiles.mapValues { it.value.sanitized() },
    devices = devices.mapValues { it.value.copy(profile = it.value.profile.sanitized()) },
    presets = presets.map { it.sanitized() },
    waitingDevices = waitingDevices.mapValues { it.value.copy(profile = it.value.profile.sanitized()) }
)
