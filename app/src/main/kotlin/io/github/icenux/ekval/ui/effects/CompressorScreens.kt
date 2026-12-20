package io.github.icenux.ekval.ui.effects

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.Response
import io.github.icenux.ekval.audio.dsp.compressedLevel
import io.github.icenux.ekval.audio.dsp.compressorBands
import io.github.icenux.ekval.audio.dsp.parametricCurve
import io.github.icenux.ekval.data.model.Compressor
import io.github.icenux.ekval.data.model.CompressorBand
import io.github.icenux.ekval.data.model.CompressorPreset
import io.github.icenux.ekval.data.model.DynamicBand
import io.github.icenux.ekval.data.model.DynamicEq
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.CardShape
import io.github.icenux.ekval.ui.components.LabeledSlider
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.formatDb
import io.github.icenux.ekval.ui.formatFrequency
import io.github.icenux.ekval.ui.formatMs
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

fun presetLabel(preset: CompressorPreset): Int = when (preset) {
    CompressorPreset.NIGHT -> R.string.compressor_night
    CompressorPreset.LOUD -> R.string.compressor_loud
    CompressorPreset.LEVEL -> R.string.compressor_level
    CompressorPreset.CUSTOM -> R.string.compressor_custom
}

private fun presetSummary(preset: CompressorPreset): Int = when (preset) {
    CompressorPreset.NIGHT -> R.string.compressor_night_summary
    CompressorPreset.LOUD -> R.string.compressor_loud_summary
    CompressorPreset.LEVEL -> R.string.compressor_level_summary
    CompressorPreset.CUSTOM -> R.string.compressor_custom_summary
}

private const val MIN_THRESHOLD_DB = -60f
private const val MAX_RATIO = 20f
private const val MIN_ATTACK_MS = 0.1
private const val MAX_ATTACK_MS = 200.0
private const val MIN_RELEASE_MS = 10.0
private const val MAX_RELEASE_MS = 2_000.0
private const val MAX_KNEE_DB = 24f
private const val MAX_BAND_GAIN_DB = 12f
private const val TENTHS = 10f

/** A slider over a logarithmic range, for times and frequencies. */
@Composable
private fun LogSlider(
    label: String,
    valueText: String,
    value: Double,
    min: Double,
    max: Double,
    onValue: (Double) -> Unit
) {
    LabeledSlider(
        label = label,
        valueText = valueText,
        value = ln(value.coerceIn(min, max)).toFloat(),
        onValueChange = { onValue(exp(it.toDouble())) },
        valueRange = ln(min).toFloat()..ln(max).toFloat()
    )
}

private fun roundTo(value: Double, step: Double): Double = (value / step).roundToInt() * step

private const val FINE_TIME_MS = 10.0
private const val FINE_STEP_MS = 0.1

/** Tenths of a millisecond for short times, whole milliseconds for long ones. */
private fun roundTime(ms: Double): Double =
    if (ms < FINE_TIME_MS) roundTo(ms, FINE_STEP_MS) else ms.roundToInt().toDouble()

@Composable
fun CompressorScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val compressor = profile.effects.compressor
    fun edit(transform: (Compressor) -> Compressor) =
        viewModel.editEffects { it.copy(compressor = transform(it.compressor)) }
    var advanced by rememberSaveable { mutableStateOf(compressor.preset == CompressorPreset.CUSTOM) }
    EffectPage(
        title = stringResource(R.string.compressor_title),
        help = R.string.help_ctx_compressor,
        enabled = compressor.enabled,
        onEnabled = { on -> edit { it.copy(enabled = on) } },
        onBack = onBack,
        description = stringResource(R.string.compressor_description)
    ) {
        Choice(listOf(false, true), advanced, { advanced = it }) {
            stringResource(if (it) R.string.compressor_advanced else R.string.compressor_simple)
        }
        if (advanced) {
            AdvancedCompressor(compressor, ::edit)
        } else {
            SimpleCompressor(compressor, ::edit)
        }
        ResetEffectButton(compressor, Compressor(enabled = compressor.enabled)) { defaults -> edit { defaults } }
    }
}

@Composable
private fun SimpleCompressor(compressor: Compressor, edit: ((Compressor) -> Compressor) -> Unit) {
    SectionCard {
        CompressorPreset.entries.forEach { preset ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = preset == compressor.preset,
                        role = Role.RadioButton,
                        onClick = { edit { it.copy(preset = preset) } }
                    )
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(presetLabel(preset)), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(presetSummary(preset)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                RadioButton(selected = preset == compressor.preset, onClick = null)
            }
        }
    }
    if (compressor.preset != CompressorPreset.CUSTOM) {
        SectionCard {
            LabeledSlider(
                label = stringResource(R.string.effect_strength),
                valueText = stringResource(R.string.percent, compressor.strength),
                value = compressor.strength.toFloat(),
                onValueChange = { v -> edit { it.copy(strength = v.roundToInt()) } },
                valueRange = 0f..100f
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedCompressor(compressor: Compressor, edit: ((Compressor) -> Compressor) -> Unit) {
    val locale = currentLocale()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    // What plays now; the first change in this mode starts from it and switches to the own bands.
    val bands = compressorBands(compressor)
    val band = bands[selected]
    fun editBand(transform: (CompressorBand) -> CompressorBand) = edit { current ->
        val start = compressorBands(current).toMutableList()
        start[selected] = transform(start[selected])
        current.copy(preset = CompressorPreset.CUSTOM, bands = start)
    }
    Text(stringResource(R.string.compressor_band), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val edges = listOf(20.0) + Compressor.CROSSOVERS_HZ + 20_000.0
        repeat(Compressor.BAND_COUNT) { index ->
            FilterChip(
                selected = index == selected,
                onClick = { selected = index },
                label = {
                    Text(
                        stringResource(
                            R.string.compressor_band_range,
                            index + 1,
                            formatFrequency(edges[index], locale),
                            formatFrequency(edges[index + 1], locale)
                        )
                    )
                }
            )
        }
    }
    TransferGraph(band, selected + 1)
    SectionCard {
        LabeledSlider(
            label = stringResource(R.string.compressor_threshold),
            valueText = formatDb(band.thresholdDb, locale),
            value = band.thresholdDb.toFloat(),
            onValueChange = { v -> editBand { it.copy(thresholdDb = v.roundToInt().toDouble()) } },
            valueRange = MIN_THRESHOLD_DB..0f
        )
        LabeledSlider(
            label = stringResource(R.string.compressor_ratio),
            valueText = String.format(locale, "%.1f : 1", band.ratio),
            value = band.ratio.toFloat(),
            onValueChange = { v -> editBand { it.copy(ratio = roundTo(v.toDouble(), 0.1)) } },
            valueRange = 1f..MAX_RATIO
        )
        LogSlider(
            stringResource(R.string.compressor_attack),
            formatMs(band.attackMs, locale),
            band.attackMs,
            MIN_ATTACK_MS,
            MAX_ATTACK_MS
        ) { v -> editBand { it.copy(attackMs = roundTime(v)) } }
        LogSlider(
            stringResource(R.string.compressor_release),
            formatMs(band.releaseMs, locale),
            band.releaseMs,
            MIN_RELEASE_MS,
            MAX_RELEASE_MS
        ) { v -> editBand { it.copy(releaseMs = roundTime(v)) } }
        LabeledSlider(
            label = stringResource(R.string.compressor_knee),
            valueText = formatDb(band.kneeDb, locale, signed = false),
            value = band.kneeDb.toFloat(),
            onValueChange = { v -> editBand { it.copy(kneeDb = v.roundToInt().toDouble()) } },
            valueRange = 0f..MAX_KNEE_DB
        )
        LabeledSlider(
            label = stringResource(R.string.compressor_pre_gain),
            valueText = formatDb(band.preGainDb, locale),
            value = band.preGainDb.toFloat(),
            onValueChange = { v -> editBand { it.copy(preGainDb = (v * TENTHS).roundToInt() / TENTHS.toDouble()) } },
            valueRange = -MAX_BAND_GAIN_DB..MAX_BAND_GAIN_DB
        )
        LabeledSlider(
            label = stringResource(R.string.compressor_makeup),
            valueText = formatDb(band.makeupDb, locale),
            value = band.makeupDb.toFloat(),
            onValueChange = { v -> editBand { it.copy(makeupDb = (v * TENTHS).roundToInt() / TENTHS.toDouble()) } },
            valueRange = -MAX_BAND_GAIN_DB..MAX_BAND_GAIN_DB
        )
    }
}

private const val TRANSFER_MIN_DB = -60.0
private const val TRANSFER_POINTS = 120
private const val TRANSFER_LABEL_DP = 32

/** Output level over input level of band [number], from −60 to 0 dBFS. */
@Composable
private fun TransferGraph(band: CompressorBand, number: Int) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val description = stringResource(R.string.graph_transfer, number)
    Surface(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        shape = CardShape,
        color = colors.surfaceContainer
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(220.dp).padding(16.dp)) {
            val left = TRANSFER_LABEL_DP.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val width = size.width - left
            fun x(db: Double) = left + ((db - TRANSFER_MIN_DB) / -TRANSFER_MIN_DB).toFloat() * width
            fun y(db: Double) = (db.coerceIn(TRANSFER_MIN_DB, 0.0) / TRANSFER_MIN_DB).toFloat() * bottom
            listOf(-60.0, -40.0, -20.0, 0.0).forEach { db ->
                drawLine(colors.outlineVariant, Offset(left, y(db)), Offset(size.width, y(db)))
                drawLine(colors.outlineVariant, Offset(x(db), 0f), Offset(x(db), bottom))
                val text = db.toInt().toString().replace('-', '−')
                label(measurer, style, text, Offset(0f, y(db)), centreY = true)
                label(measurer, style, text, Offset(x(db), bottom + 4.dp.toPx()), centreX = true)
            }
            val path = Path()
            for (i in 0..TRANSFER_POINTS) {
                val input = TRANSFER_MIN_DB * (1 - i.toDouble() / TRANSFER_POINTS)
                val point = Offset(x(input), y(compressedLevel(band, input)))
                if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(path, colors.primary, style = Stroke(width = 3.dp.toPx()))
            val knee = Offset(x(band.thresholdDb), y(compressedLevel(band, band.thresholdDb)))
            drawCircle(colors.primary.copy(alpha = 0.3f), 14.dp.toPx(), knee)
            drawCircle(colors.primary, 7.dp.toPx(), knee)
        }
    }
}

/** A dynamic band drawn at its full cut: a bell one octave wide. */
private const val DYNAMIC_Q = 1.41

fun dynamicCurve(eq: DynamicEq): Response =
    parametricCurve(eq.bands.map { ParametricFilter(FilterType.PEAKING, it.frequencyHz, it.gainDb, DYNAMIC_Q) })

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DynamicEqScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val eq = profile.effects.dynamicEq
    val locale = currentLocale()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, (eq.bands.size - 1).coerceAtLeast(0))
    fun edit(transform: (DynamicEq) -> DynamicEq) =
        viewModel.editEffects { it.copy(dynamicEq = transform(it.dynamicEq)) }
    fun editBand(transform: (DynamicBand) -> DynamicBand) = edit { current ->
        current.copy(
            bands = current.bands.mapIndexed { i, b ->
                if (i ==
                    index
                ) {
                    transform(b)
                } else {
                    b
                }
            }
        )
    }
    EffectPage(
        title = stringResource(R.string.dynamic_eq_title),
        help = R.string.help_ctx_dynamic_eq,
        enabled = eq.enabled,
        onEnabled = { on -> edit { it.copy(enabled = on) } },
        onBack = onBack,
        description = stringResource(R.string.dynamic_eq_description)
    ) {
        ResponseGraph(
            dynamicCurve(eq),
            effect = stringResource(R.string.dynamic_eq_title),
            markerHz = eq.bands.getOrNull(index)?.frequencyHz
        )
        Text(stringResource(R.string.compressor_band), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            eq.bands.forEachIndexed { i, _ ->
                FilterChip(selected = i == index, onClick = { selected = i }, label = { Text((i + 1).toString()) })
            }
            if (eq.bands.size < DynamicEq.MAX_BANDS) {
                FilterChip(
                    selected = false,
                    onClick = {
                        edit { it.copy(bands = it.bands + DynamicBand()) }
                        selected = eq.bands.size
                    },
                    label = { Text(stringResource(R.string.dynamic_eq_add)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp)) }
                )
            }
        }
        val band = eq.bands.getOrNull(index)
        if (band != null) {
            DynamicBandControls(band, locale, ::editBand)
            OutlinedButton(
                onClick = {
                    edit { current -> current.copy(bands = current.bands.filterIndexed { i, _ -> i != index }) }
                    selected = (index - 1).coerceAtLeast(0)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(18.dp))
                Text(stringResource(R.string.dynamic_eq_remove), modifier = Modifier.padding(start = 8.dp))
            }
        }
        ResetEffectButton(eq, DynamicEq(enabled = eq.enabled)) { defaults ->
            edit { defaults }
            selected = 0
        }
    }
}

private const val MAX_DYNAMIC_CUT_DB = -12f

@Composable
private fun DynamicBandControls(band: DynamicBand, locale: Locale, editBand: ((DynamicBand) -> DynamicBand) -> Unit) {
    SectionCard {
        LogSlider(
            stringResource(R.string.effect_frequency),
            formatFrequency(band.frequencyHz, locale),
            band.frequencyHz,
            20.0,
            20_000.0
        ) { v -> editBand { it.copy(frequencyHz = v.roundToInt().toDouble()) } }
        LabeledSlider(
            label = stringResource(R.string.compressor_threshold),
            valueText = formatDb(band.thresholdDb, locale),
            value = band.thresholdDb.toFloat(),
            onValueChange = { v -> editBand { it.copy(thresholdDb = v.roundToInt().toDouble()) } },
            valueRange = MIN_THRESHOLD_DB..0f
        )
        LabeledSlider(
            label = stringResource(R.string.dynamic_eq_gain),
            valueText = formatDb(band.gainDb, locale),
            value = band.gainDb.toFloat(),
            onValueChange = { v -> editBand { it.copy(gainDb = (v * TENTHS).roundToInt() / TENTHS.toDouble()) } },
            valueRange = MAX_DYNAMIC_CUT_DB..0f
        )
        LogSlider(
            stringResource(R.string.compressor_attack),
            formatMs(band.attackMs, locale),
            band.attackMs,
            MIN_ATTACK_MS,
            MAX_ATTACK_MS
        ) { v -> editBand { it.copy(attackMs = roundTime(v)) } }
        LogSlider(
            stringResource(R.string.compressor_release),
            formatMs(band.releaseMs, locale),
            band.releaseMs,
            MIN_RELEASE_MS,
            MAX_RELEASE_MS
        ) { v -> editBand { it.copy(releaseMs = roundTime(v)) } }
    }
}
