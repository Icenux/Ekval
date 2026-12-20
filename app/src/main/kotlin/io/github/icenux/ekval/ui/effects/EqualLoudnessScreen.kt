package io.github.icenux.ekval.ui.effects

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.Listening
import io.github.icenux.ekval.audio.dsp.equalLoudnessCurve
import io.github.icenux.ekval.data.model.EqualLoudness
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.LabeledSlider
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.eq.outputTitle
import io.github.icenux.ekval.ui.formatDb
import kotlin.math.roundToInt

private const val LOW_PROBE_HZ = 60.0
private const val HIGH_PROBE_HZ = 10_000.0

@Composable
fun EqualLoudnessScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val volume by viewModel.volumePercent.collectAsStateWithLifecycle()
    val loudness = profile.effects.equalLoudness
    val locale = currentLocale()
    fun edit(transform: (EqualLoudness) -> EqualLoudness) =
        viewModel.editEffects { it.copy(equalLoudness = transform(it.equalLoudness)) }
    EffectPage(
        title = stringResource(R.string.equal_loudness_title),
        help = R.string.help_ctx_equal_loudness,
        enabled = loudness.enabled,
        onEnabled = { on -> edit { it.copy(enabled = on) } },
        onBack = onBack,
        description = stringResource(R.string.equal_loudness_description)
    ) {
        val curve = equalLoudnessCurve(loudness, Listening(volume))
        ResponseGraph(curve, effect = stringResource(R.string.equal_loudness_title))
        SectionCard {
            ValueRow(stringResource(R.string.loudness_system_volume), stringResource(R.string.percent, volume))
            if (loudness.calibrated) {
                Text(
                    stringResource(
                        R.string.loudness_current_correction,
                        formatDb(curve.gainDb(LOW_PROBE_HZ), locale),
                        formatDb(curve.gainDb(HIGH_PROBE_HZ), locale)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                val reference = loudness.referencePercent ?: 0
                LabeledSlider(
                    label = stringResource(R.string.loudness_threshold),
                    valueText = stringResource(R.string.percent, loudness.thresholdPercent),
                    value = loudness.thresholdPercent.toFloat(),
                    onValueChange = { v ->
                        edit { it.copy(thresholdPercent = v.roundToInt().coerceAtMost(reference)) }
                    },
                    valueRange = 0f..100f
                )
                LabeledSlider(
                    label = stringResource(R.string.loudness_reference),
                    valueText = stringResource(R.string.percent, reference),
                    value = reference.toFloat(),
                    onValueChange = { v ->
                        val value = v.roundToInt().coerceAtLeast(1)
                        edit {
                            it.copy(
                                referencePercent = value,
                                thresholdPercent = it.thresholdPercent.coerceAtMost(value)
                            )
                        }
                    },
                    valueRange = 1f..100f
                )
            } else {
                Text(
                    stringResource(R.string.loudness_not_calibrated, outputTitle(output)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
        }
        Button(
            onClick = {
                val reference = volume.coerceAtLeast(1)
                edit {
                    it.copy(
                        referencePercent = reference,
                        thresholdPercent = it.thresholdPercent.coerceAtMost(reference)
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(painterResource(R.drawable.ic_tune), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.loudness_calibrate, volume))
        }
        ResetEffectButton(loudness, EqualLoudness(enabled = loudness.enabled)) { defaults -> edit { defaults } }
    }
}
