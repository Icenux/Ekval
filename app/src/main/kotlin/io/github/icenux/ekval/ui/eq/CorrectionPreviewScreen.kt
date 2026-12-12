package io.github.icenux.ekval.ui.eq

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.previewCorrection
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SubPage
import io.github.icenux.ekval.ui.formatDb
import io.github.icenux.ekval.ui.theme.LocalPreEqColors

/** Shows a headphone correction as this device will play it, before it replaces the pre-EQ. */
@Composable
fun CorrectionPreviewScreen(viewModel: MainViewModel, onDone: () -> Unit) {
    val candidate by viewModel.candidate.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val chosen = candidate
    if (chosen == null) {
        LaunchedEffect(Unit) { onDone() }
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val preview = remember(chosen.source) { previewCorrection(chosen.source, viewModel.currentSpec()) }
    val colors = MaterialTheme.colorScheme

    SubPage(
        title = chosen.name,
        onBack = {
            viewModel.candidate.value = null
            onDone()
        }
    ) { modifier ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (chosen.sources.size > 1) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CorrectionFormat.entries.filter { it in chosen.sources }.forEachIndexed { index, format ->
                        SegmentedButton(
                            selected = chosen.format == format,
                            onClick = { viewModel.candidate.value = chosen.copy(format = format) },
                            shape = SegmentedButtonDefaults.itemShape(index, chosen.sources.size)
                        ) { Text(stringResource(format.labelRes)) }
                    }
                }
            }
            SectionCard {
                CorrectionGraph(
                    target = { preview.target.gainDb(it) },
                    played = { preview.played.gainDb(it) },
                    colors = GraphColors(
                        result = colors.onSurfaceVariant,
                        correction = LocalPreEqColors.current.color,
                        node = colors.primary,
                        selectedHalo = colors.primary,
                        grid = colors.outlineVariant,
                        label = colors.onSurfaceVariant
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Text(
                    stringResource(R.string.import_legend),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            SectionCard {
                Fact(stringResource(R.string.import_format), stringResource(chosen.format.labelRes))
                Fact(stringResource(R.string.import_bands), preview.bandCount.toString())
                Fact(
                    stringResource(R.string.import_deviation),
                    stringResource(
                        R.string.import_deviation_value,
                        formatDb(preview.deviation.maxDb, locale, signed = false),
                        formatDb(preview.deviation.meanDb, locale, signed = false)
                    )
                )
            }
            InfoCard(
                title = stringResource(R.string.import_deviation_title),
                text = stringResource(R.string.import_deviation_text)
            )
            Button(
                onClick = {
                    viewModel.applyCandidate()
                    onDone()
                },
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
            ) {
                Text(stringResource(R.string.import_apply, stringResource(output.labelRes)))
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

val CorrectionFormat.labelRes: Int
    get() = when (this) {
        CorrectionFormat.PARAMETRIC -> R.string.eq_pre_source_parametric
        CorrectionFormat.GRAPHIC -> R.string.eq_pre_source_graphic
    }
