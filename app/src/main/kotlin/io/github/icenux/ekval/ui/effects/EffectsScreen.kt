package io.github.icenux.ekval.ui.effects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.engine.BuiltInKind
import io.github.icenux.ekval.data.model.Clarity
import io.github.icenux.ekval.data.model.CompressorPreset
import io.github.icenux.ekval.data.model.Effects
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.Routes
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading
import io.github.icenux.ekval.ui.eq.outputTitle
import io.github.icenux.ekval.ui.formatDb
import io.github.icenux.ekval.ui.formatFrequency
import kotlin.math.roundToInt

/** The Effects tab: every effect besides the EQ, grouped as in the design. */
@Composable
fun EffectsScreen(viewModel: MainViewModel, onOpen: (String) -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.tab_effects), style = MaterialTheme.typography.headlineLarge)
            Text(
                stringResource(R.string.effects_profile_of, outputTitle(output)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // The effects can be set while the main switch is off, but nothing of them plays.
        if (settings?.enabled == false) {
            InfoCard(
                title = stringResource(R.string.engine_off),
                text = stringResource(R.string.effects_off_text),
                icon = R.drawable.ic_power_settings_new
            )
        }
        val effects = profile.effects
        val locale = currentLocale()
        val supported = viewModel.builtInSupport
        fun edit(transform: (Effects) -> Effects) = viewModel.editEffects(transform)

        SectionHeading(stringResource(R.string.effects_group_dynamics))
        SectionCard {
            EffectRow(
                title = stringResource(R.string.compressor_title),
                subtitle = if (effects.compressor.preset == CompressorPreset.CUSTOM) {
                    stringResource(R.string.compressor_advanced)
                } else {
                    stringResource(
                        R.string.compressor_summary,
                        stringResource(presetLabel(effects.compressor.preset)),
                        effects.compressor.strength
                    )
                },
                icon = R.drawable.ic_compress,
                enabled = effects.compressor.enabled,
                onEnabled = { on -> edit { it.copy(compressor = it.compressor.copy(enabled = on)) } },
                onOpen = { onOpen(Routes.COMPRESSOR) }
            )
            EffectRow(
                title = stringResource(R.string.dynamic_eq_title),
                subtitle = pluralStringResource(
                    R.plurals.dynamic_eq_bands,
                    effects.dynamicEq.bands.size,
                    effects.dynamicEq.bands.size
                ),
                icon = R.drawable.ic_dynamic,
                enabled = effects.dynamicEq.enabled,
                onEnabled = { on -> edit { it.copy(dynamicEq = it.dynamicEq.copy(enabled = on)) } },
                onOpen = { onOpen(Routes.DYNAMIC_EQ) }
            )
        }

        SectionHeading(stringResource(R.string.effects_group_bass))
        SectionCard {
            val bass = effects.bassTuner
            EffectRow(
                title = stringResource(R.string.bass_tuner_title),
                subtitle = stringResource(
                    R.string.bass_tuner_summary,
                    stringResource(bassTypeLabel(bass.type)),
                    bass.cutoffHz.roundToInt(),
                    formatDb(bass.gainDb, locale)
                ),
                icon = R.drawable.ic_bass,
                enabled = bass.enabled,
                onEnabled = { on -> edit { it.copy(bassTuner = it.bassTuner.copy(enabled = on)) } },
                onOpen = { onOpen(Routes.BASS_TUNER) }
            )
            val loudness = effects.equalLoudness
            EffectRow(
                title = stringResource(R.string.equal_loudness_title),
                subtitle = loudness.referencePercent?.let { stringResource(R.string.loudness_calibrated_at, it) }
                    ?: stringResource(R.string.loudness_uncalibrated),
                icon = R.drawable.ic_ear,
                enabled = loudness.enabled,
                onEnabled = { on -> edit { it.copy(equalLoudness = it.equalLoudness.copy(enabled = on)) } },
                onOpen = { onOpen(Routes.EQUAL_LOUDNESS) }
            )
            if (BuiltInKind.BASS_BOOST in supported) {
                EffectRow(
                    title = stringResource(R.string.bass_boost_title),
                    subtitle = stringResource(R.string.percent, effects.bassBoost.strength),
                    icon = R.drawable.ic_volume_up,
                    enabled = effects.bassBoost.enabled,
                    onEnabled = { on -> edit { it.copy(bassBoost = it.bassBoost.copy(enabled = on)) } },
                    onOpen = { onOpen(Routes.BASS_BOOST) }
                )
            }
            if (BuiltInKind.LOUDNESS in supported) {
                EffectRow(
                    title = stringResource(R.string.loudness_title),
                    subtitle = formatDb(effects.loudness.gainDb, locale),
                    icon = R.drawable.ic_loudness,
                    enabled = effects.loudness.enabled,
                    onEnabled = { on -> edit { it.copy(loudness = it.loudness.copy(enabled = on)) } },
                    onOpen = { onOpen(Routes.LOUDNESS) }
                )
            }
            EffectRow(
                title = stringResource(R.string.clarity_title),
                subtitle = stringResource(
                    R.string.clarity_summary,
                    formatFrequency(Clarity.FREQUENCY_HZ, locale),
                    formatDb(effects.clarity.gainDb, locale)
                ),
                icon = R.drawable.ic_clarity,
                enabled = effects.clarity.enabled,
                onEnabled = { on -> edit { it.copy(clarity = it.clarity.copy(enabled = on)) } },
                onOpen = { onOpen(Routes.CLARITY) }
            )
        }

        SectionHeading(stringResource(R.string.effects_group_space))
        SectionCard {
            if (BuiltInKind.REVERB in supported) {
                EffectRow(
                    title = stringResource(R.string.reverb_title),
                    subtitle = stringResource(roomLabel(effects.reverb.room)),
                    icon = R.drawable.ic_reverb,
                    enabled = effects.reverb.enabled,
                    onEnabled = { on -> edit { it.copy(reverb = it.reverb.copy(enabled = on)) } },
                    onOpen = { onOpen(Routes.REVERB) }
                )
            }
            if (BuiltInKind.VIRTUALIZER in supported) {
                EffectRow(
                    title = stringResource(R.string.virtualizer_title),
                    subtitle = stringResource(R.string.percent, effects.virtualizer.strength),
                    icon = R.drawable.ic_virtualizer,
                    enabled = effects.virtualizer.enabled,
                    onEnabled = { on -> edit { it.copy(virtualizer = it.virtualizer.copy(enabled = on)) } },
                    onOpen = { onOpen(Routes.VIRTUALIZER) }
                )
            }
            val balance = profile.balance
            LinkRow(
                title = stringResource(R.string.panorama_title),
                subtitle = stringResource(
                    R.string.panorama_summary,
                    stringResource(Balance.positionLabel(balance)),
                    Balance.leftPercent(balance),
                    Balance.rightPercent(balance)
                ),
                icon = R.drawable.ic_swap_horiz,
                onClick = { onOpen(Routes.PANORAMA) },
                trailing = Balance.shortText(
                    balance,
                    stringResource(R.string.panorama_left_short),
                    stringResource(R.string.panorama_right_short)
                )
            )
        }
    }
}
