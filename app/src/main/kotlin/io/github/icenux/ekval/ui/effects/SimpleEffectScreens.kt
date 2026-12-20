package io.github.icenux.ekval.ui.effects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.clarityCurve
import io.github.icenux.ekval.audio.engine.BuiltInKind
import io.github.icenux.ekval.data.model.BassBoost
import io.github.icenux.ekval.data.model.Clarity
import io.github.icenux.ekval.data.model.Effects
import io.github.icenux.ekval.data.model.Loudness
import io.github.icenux.ekval.data.model.Reverb
import io.github.icenux.ekval.data.model.ReverbRoom
import io.github.icenux.ekval.data.model.Virtualizer
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LabeledSlider
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.formatDb
import io.github.icenux.ekval.ui.formatFrequency
import java.util.Locale
import kotlin.math.roundToInt

/** Changes the effects of the current output. */
fun MainViewModel.editEffects(transform: (Effects) -> Effects) =
    editProfile { it.copy(effects = transform(it.effects)) }

@Composable
internal fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

private const val TENTHS = 10.0

internal fun roundTenth(value: Float): Double = (value * TENTHS).roundToInt() / TENTHS

@Composable
fun ClarityScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val clarity = profile.effects.clarity
    val locale = currentLocale()
    EffectPage(
        title = stringResource(R.string.clarity_title),
        help = R.string.help_ctx_clarity,
        enabled = clarity.enabled,
        onEnabled = { on -> viewModel.editEffects { it.copy(clarity = it.clarity.copy(enabled = on)) } },
        onBack = onBack,
        description = stringResource(R.string.clarity_description)
    ) {
        ResponseGraph(
            clarityCurve(clarity),
            effect = stringResource(R.string.clarity_title),
            markerHz = Clarity.FREQUENCY_HZ
        )
        SectionCard {
            ValueRow(stringResource(R.string.effect_frequency), formatFrequency(Clarity.FREQUENCY_HZ, locale))
            LabeledSlider(
                label = stringResource(R.string.effect_gain),
                valueText = formatDb(clarity.gainDb, locale),
                value = clarity.gainDb.toFloat(),
                onValueChange = { v ->
                    viewModel.editEffects { it.copy(clarity = it.clarity.copy(gainDb = roundTenth(v))) }
                },
                valueRange = 0f..Clarity.MAX_GAIN_DB.toFloat()
            )
        }
        ResetEffectButton(clarity, Clarity(enabled = clarity.enabled)) { defaults ->
            viewModel.editEffects { it.copy(clarity = defaults) }
        }
    }
}

/** A label and its value on one line, inside a card. */
@Composable
internal fun ValueRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The page of an effect built into Android. On a device without it the switch is off and
 * locked; when the platform refuses it on the playing audio, that is said too.
 */
@Composable
private fun BuiltInPage(
    viewModel: MainViewModel,
    kind: BuiltInKind,
    title: String,
    description: String,
    enabled: Boolean,
    onEnabled: (Boolean) -> Unit,
    onBack: () -> Unit,
    help: Int,
    content: @Composable () -> Unit
) {
    val backend by viewModel.backend.collectAsStateWithLifecycle()
    val supported = kind in viewModel.builtInSupport
    EffectPage(
        title = title,
        enabled = enabled && supported,
        onEnabled = onEnabled,
        onBack = onBack,
        description = description,
        switchable = supported,
        help = help,
        header = {
            when {
                !supported -> InfoCard(
                    title = stringResource(R.string.builtin_unsupported_title),
                    text = stringResource(R.string.builtin_unsupported_text),
                    icon = R.drawable.ic_error,
                    error = true
                )

                enabled && kind in backend.refusedBuiltIns -> InfoCard(
                    title = stringResource(R.string.builtin_refused_title),
                    text = stringResource(R.string.builtin_refused_text),
                    icon = R.drawable.ic_error,
                    error = true
                )

                else -> SupportChip(R.string.builtin_supported)
            }
        }
    ) { content() }
}

@Composable
fun BassBoostScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val boost = profile.effects.bassBoost
    BuiltInPage(
        viewModel,
        BuiltInKind.BASS_BOOST,
        stringResource(R.string.bass_boost_title),
        stringResource(R.string.bass_boost_description),
        boost.enabled,
        { on -> viewModel.editEffects { it.copy(bassBoost = it.bassBoost.copy(enabled = on)) } },
        onBack,
        R.string.help_ctx_bass_boost
    ) {
        SectionCard {
            LabeledSlider(
                label = stringResource(R.string.effect_strength),
                valueText = stringResource(R.string.percent, boost.strength),
                value = boost.strength.toFloat(),
                onValueChange = { v ->
                    viewModel.editEffects { it.copy(bassBoost = it.bassBoost.copy(strength = v.roundToInt())) }
                },
                valueRange = 0f..100f
            )
        }
        ResetEffectButton(boost, BassBoost(enabled = boost.enabled)) { defaults ->
            viewModel.editEffects { it.copy(bassBoost = defaults) }
        }
    }
}

@Composable
fun LoudnessScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val loudness = profile.effects.loudness
    val locale = currentLocale()
    BuiltInPage(
        viewModel,
        BuiltInKind.LOUDNESS,
        stringResource(R.string.loudness_title),
        stringResource(R.string.loudness_description),
        loudness.enabled,
        { on -> viewModel.editEffects { it.copy(loudness = it.loudness.copy(enabled = on)) } },
        onBack,
        R.string.help_ctx_loudness
    ) {
        SectionCard {
            LabeledSlider(
                label = stringResource(R.string.effect_gain),
                valueText = formatDb(loudness.gainDb, locale),
                value = loudness.gainDb.toFloat(),
                onValueChange = { v ->
                    viewModel.editEffects { it.copy(loudness = it.loudness.copy(gainDb = roundTenth(v))) }
                },
                valueRange = 0f..Loudness.MAX_GAIN_DB.toFloat()
            )
        }
        ResetEffectButton(loudness, Loudness(enabled = loudness.enabled)) { defaults ->
            viewModel.editEffects { it.copy(loudness = defaults) }
        }
    }
}

@Composable
fun VirtualizerScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val virtualizer = profile.effects.virtualizer
    BuiltInPage(
        viewModel,
        BuiltInKind.VIRTUALIZER,
        stringResource(R.string.virtualizer_title),
        stringResource(R.string.virtualizer_description),
        virtualizer.enabled,
        { on -> viewModel.editEffects { it.copy(virtualizer = it.virtualizer.copy(enabled = on)) } },
        onBack,
        R.string.help_ctx_virtualizer
    ) {
        SectionCard {
            LabeledSlider(
                label = stringResource(R.string.effect_strength),
                valueText = stringResource(R.string.percent, virtualizer.strength),
                value = virtualizer.strength.toFloat(),
                onValueChange = { v ->
                    viewModel.editEffects { it.copy(virtualizer = it.virtualizer.copy(strength = v.roundToInt())) }
                },
                valueRange = 0f..100f
            )
        }
        ResetEffectButton(virtualizer, Virtualizer(enabled = virtualizer.enabled)) { defaults ->
            viewModel.editEffects { it.copy(virtualizer = defaults) }
        }
    }
}

/** The name of a reverb room. */
fun roomLabel(room: ReverbRoom): Int = when (room) {
    ReverbRoom.SMALL_ROOM -> R.string.reverb_small_room
    ReverbRoom.MEDIUM_ROOM -> R.string.reverb_medium_room
    ReverbRoom.LARGE_ROOM -> R.string.reverb_large_room
    ReverbRoom.MEDIUM_HALL -> R.string.reverb_medium_hall
    ReverbRoom.LARGE_HALL -> R.string.reverb_large_hall
    ReverbRoom.PLATE -> R.string.reverb_plate
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReverbScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val reverb = profile.effects.reverb
    BuiltInPage(
        viewModel,
        BuiltInKind.REVERB,
        stringResource(R.string.reverb_title),
        stringResource(R.string.reverb_description),
        reverb.enabled,
        { on -> viewModel.editEffects { it.copy(reverb = it.reverb.copy(enabled = on)) } },
        onBack,
        R.string.help_ctx_reverb
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReverbRoom.entries.forEach { room ->
                FilterChip(
                    selected = room == reverb.room,
                    onClick = { viewModel.editEffects { it.copy(reverb = it.reverb.copy(room = room)) } },
                    label = { Text(stringResource(roomLabel(room))) }
                )
            }
        }
        ResetEffectButton(reverb, Reverb(enabled = reverb.enabled)) { defaults ->
            viewModel.editEffects { it.copy(reverb = defaults) }
        }
    }
}
