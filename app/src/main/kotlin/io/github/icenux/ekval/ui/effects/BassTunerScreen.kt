package io.github.icenux.ekval.ui.effects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.bassGainCurve
import io.github.icenux.ekval.audio.dsp.bassPostGainCurve
import io.github.icenux.ekval.data.model.BassTuner
import io.github.icenux.ekval.data.model.BassType
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.LabeledSlider
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.formatDb
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

fun bassTypeLabel(type: BassType): Int = when (type) {
    BassType.NATURAL -> R.string.bass_type_natural
    BassType.TRANSIENT -> R.string.bass_type_transient
    BassType.SUSTAIN -> R.string.bass_type_sustain
}

private val BASS_RANGE = GraphRange(
    lowHz = 20.0,
    highHz = 500.0,
    minDb = -12.0,
    maxDb = 12.0,
    gridHz = listOf(50.0, 100.0, 200.0)
)

@Composable
fun BassTunerScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val bass = profile.effects.bassTuner
    val locale = currentLocale()
    fun edit(transform: (BassTuner) -> BassTuner) =
        viewModel.editEffects { it.copy(bassTuner = transform(it.bassTuner)) }
    EffectPage(
        title = stringResource(R.string.bass_tuner_title),
        help = R.string.help_ctx_bass_tuner,
        enabled = bass.enabled,
        onEnabled = { on -> edit { it.copy(enabled = on) } },
        onBack = onBack,
        description = stringResource(R.string.bass_tuner_description)
    ) {
        ResponseGraph(bassGainCurve(bass) + bassPostGainCurve(bass), range = BASS_RANGE, markerHz = bass.cutoffHz)
        Choice(BassType.entries, bass.type, { type ->
            edit { it.copy(type = type) }
        }) { stringResource(bassTypeLabel(it)) }
        SectionCard {
            // The cutoff moves on a logarithmic scale, like the graph.
            val low = ln(BassTuner.MIN_CUTOFF_HZ).toFloat()
            val high = ln(BassTuner.MAX_CUTOFF_HZ).toFloat()
            LabeledSlider(
                label = stringResource(R.string.bass_cutoff),
                valueText = stringResource(R.string.hertz, bass.cutoffHz.roundToInt()),
                value = ln(bass.cutoffHz).toFloat(),
                onValueChange = { v -> edit { it.copy(cutoffHz = exp(v.toDouble()).roundToInt().toDouble()) } },
                valueRange = low..high
            )
            val max = BassTuner.MAX_GAIN_DB.toFloat()
            LabeledSlider(
                label = stringResource(R.string.effect_gain),
                valueText = formatDb(bass.gainDb, locale),
                value = bass.gainDb.toFloat(),
                onValueChange = { v -> edit { it.copy(gainDb = roundTenth(v)) } },
                valueRange = -max..max
            )
            LabeledSlider(
                label = stringResource(R.string.bass_post_gain),
                valueText = formatDb(bass.postGainDb, locale),
                value = bass.postGainDb.toFloat(),
                onValueChange = { v -> edit { it.copy(postGainDb = roundTenth(v)) } },
                valueRange = -max..max
            )
        }
        val defaults = BassTuner(enabled = true)
        OutlinedButton(
            onClick = { edit { defaults } },
            enabled = bass != defaults,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(horizontalArrangement = Arrangement.Center) {
                Icon(
                    painterResource(R.drawable.ic_restart_alt),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.effect_reset))
            }
        }
    }
}
