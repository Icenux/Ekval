package io.github.icenux.ekval.ui.attenuator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import io.github.icenux.ekval.audio.dsp.EngineConfig
import io.github.icenux.ekval.data.model.Attenuator
import io.github.icenux.ekval.data.model.Limiter
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.LabeledSlider
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SubPage
import io.github.icenux.ekval.ui.components.SwitchRow
import io.github.icenux.ekval.ui.effects.ResetEffectButton
import io.github.icenux.ekval.ui.formatDb
import io.github.icenux.ekval.ui.formatMs

@Composable
fun AttenuatorScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val config by viewModel.engineConfig.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val attenuator = profile.attenuator
    val limiter = profile.limiter
    fun setAttenuator(value: Attenuator) = viewModel.editProfile { it.copy(attenuator = value) }
    fun setLimiter(value: Limiter) = viewModel.editProfile { it.copy(limiter = value) }

    // With automatic headroom the reduction equals the highest point of the curve.
    val peakDb = config.peakDb()

    SubPage(title = stringResource(R.string.attenuator_page_title), onBack = onBack) { modifier ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // The same switch as the preamp's row on the equalizer: off, the sound stays at 0 dB.
            SectionCard {
                SwitchRow(
                    title = stringResource(R.string.attenuator_title),
                    subtitle = null,
                    checked = attenuator.enabled,
                    onCheckedChange = { setAttenuator(attenuator.copy(enabled = it)) }
                )
                SwitchRow(
                    title = stringResource(R.string.attenuator_auto),
                    subtitle = null,
                    checked = attenuator.automatic,
                    onCheckedChange = { setAttenuator(attenuator.copy(automatic = it)) },
                    enabled = attenuator.enabled
                )
                Text(
                    when {
                        !attenuator.enabled ->
                            stringResource(R.string.attenuator_off_explained, formatDb(peakDb, locale))

                        attenuator.automatic && peakDb > 0.0 -> stringResource(
                            R.string.attenuator_auto_explained,
                            formatDb(peakDb, locale),
                            formatDb(-peakDb, locale)
                        )

                        attenuator.automatic -> stringResource(R.string.attenuator_auto_nothing)

                        else -> stringResource(R.string.attenuator_manual_explained, formatDb(peakDb, locale))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                AnimatedVisibility(
                    visible = !attenuator.automatic,
                    enter = expandVertically() + fadeIn(),
                    exit =
                        shrinkVertically() + fadeOut()
                ) {
                    LabeledSlider(
                        label = stringResource(R.string.attenuator_manual),
                        valueText = formatDb(attenuator.manualDb, locale),
                        value = attenuator.manualDb.toFloat(),
                        onValueChange = { setAttenuator(attenuator.copy(manualDb = AttenuatorLimits.roundDb(it))) },
                        valueRange = -AttenuatorLimits.MAX_PREAMP_DB..AttenuatorLimits.MAX_PREAMP_DB,
                        enabled = attenuator.enabled
                    )
                }
            }
            SectionCard {
                SwitchRow(
                    title = stringResource(R.string.limiter_title),
                    subtitle = stringResource(R.string.limiter_subtitle),
                    checked = limiter.enabled,
                    onCheckedChange = { setLimiter(limiter.copy(enabled = it)) }
                )
                AnimatedVisibility(
                    visible = limiter.enabled,
                    enter = expandVertically() + fadeIn(),
                    exit =
                        shrinkVertically() + fadeOut()
                ) {
                    Column {
                        LabeledSlider(
                            label = stringResource(R.string.limiter_threshold),
                            valueText = formatDb(limiter.thresholdDb, locale),
                            value = limiter.thresholdDb.toFloat(),
                            onValueChange = { setLimiter(limiter.copy(thresholdDb = AttenuatorLimits.roundDb(it))) },
                            valueRange = AttenuatorLimits.MIN_THRESHOLD_DB..0f
                        )
                        LabeledSlider(
                            label = stringResource(R.string.limiter_attack),
                            valueText = formatMs(limiter.attackMs, locale),
                            value = limiter.attackMs.toFloat(),
                            onValueChange = { setLimiter(limiter.copy(attackMs = AttenuatorLimits.roundMs(it))) },
                            valueRange = AttenuatorLimits.MIN_ATTACK_MS..AttenuatorLimits.MAX_ATTACK_MS
                        )
                        LabeledSlider(
                            label = stringResource(R.string.limiter_release),
                            valueText = formatMs(limiter.releaseMs, locale),
                            value = limiter.releaseMs.toFloat(),
                            onValueChange = { setLimiter(limiter.copy(releaseMs = AttenuatorLimits.roundMs(it))) },
                            valueRange = AttenuatorLimits.MIN_RELEASE_MS..AttenuatorLimits.MAX_RELEASE_MS
                        )
                    }
                }
            }
            ResetEffectButton(
                current = attenuator to limiter,
                defaults = Attenuator(enabled = attenuator.enabled) to Limiter(enabled = limiter.enabled)
            ) { (preamp, limits) -> viewModel.editProfile { it.copy(attenuator = preamp, limiter = limits) } }
        }
    }
}

/**
 * The highest point of what the two EQ stages play over both channels, never below 0 dB: the Bass
 * Tuner gain of the first stage plus the equalizer and effect curves of the second, the same sum
 * the automatic preamp lowers the sound by.
 */
fun EngineConfig.peakDb(): Double {
    var peak = 0.0
    for (channel in postEqDb.indices) {
        for (band in 0 until bandCount) {
            peak = maxOf(peak, (preEqDb[channel][band] + postEqDb[channel][band]).toDouble())
        }
    }
    return peak
}
