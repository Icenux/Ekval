package io.github.icenux.ekval.ui.effects

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.Response
import io.github.icenux.ekval.ui.components.CardShape
import io.github.icenux.ekval.ui.help.ContextHelp
import io.github.icenux.ekval.ui.help.HelpArticle
import io.github.icenux.ekval.ui.help.LocalHelpNavigator
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

/** How long an effect's controls take to appear or go when it is switched. */
internal const val EFFECT_SWITCH_MS = 300

/**
 * The page of one effect: its name and switch in the top bar, a line on what it does, and its
 * controls, which are shown only while it is on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectPage(
    title: String,
    enabled: Boolean,
    onEnabled: (Boolean) -> Unit,
    onBack: () -> Unit,
    description: String? = null,
    switchable: Boolean = true,
    @StringRes help: Int? = null,
    header: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (help != null) {
                        var showing by rememberSaveable { mutableStateOf(false) }
                        val openArticle = LocalHelpNavigator.current
                        IconButton(onClick = { showing = true }) {
                            Icon(painterResource(R.drawable.ic_help), stringResource(R.string.help_about_effect, title))
                        }
                        if (showing) {
                            ContextHelp(
                                title = title,
                                text = help,
                                onOpenArticle = {
                                    showing = false
                                    openArticle(HelpArticle.EFFECTS)
                                },
                                onDismiss = { showing = false }
                            )
                        }
                    }
                    val label = stringResource(R.string.effect_switch, title)
                    Switch(
                        checked = enabled,
                        onCheckedChange = onEnabled,
                        enabled = switchable,
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .semantics { contentDescription = label }
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            header()
            AnimatedVisibility(
                visible = enabled,
                enter = fadeIn(tween(EFFECT_SWITCH_MS)) + expandVertically(tween(EFFECT_SWITCH_MS)),
                exit = fadeOut(tween(EFFECT_SWITCH_MS)) + shrinkVertically(tween(EFFECT_SWITCH_MS))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }
}

/** A row of the effects list: opens the effect's page, the switch turns it on or off. */
@Composable
fun EffectRow(
    title: String,
    subtitle: String,
    icon: Int,
    enabled: Boolean,
    onEnabled: (Boolean) -> Unit,
    onOpen: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(9.dp).size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val label = stringResource(R.string.effect_switch, title)
        Switch(
            checked = enabled,
            onCheckedChange = onEnabled,
            modifier = Modifier.semantics { contentDescription = label }
        )
    }
}

/** A segmented choice of [options]; [label] gives each its text. */
@Composable
fun <T> Choice(options: List<T>, selected: T, onSelect: (T) -> Unit, label: @Composable (T) -> String) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size)
            ) { Text(label(option), maxLines = 1) }
        }
    }
}

/** The frequency and gain ranges of a [ResponseGraph]; the defaults are the whole audible range, ±12 dB. */
@Suppress("MagicNumber")
data class GraphRange(
    val lowHz: Double = 20.0,
    val highHz: Double = 20_000.0,
    val minDb: Double = -12.0,
    val maxDb: Double = 12.0,
    val gridHz: List<Double> = listOf(100.0, 1_000.0, 10_000.0),
    val gridDb: List<Double> = listOf(-12.0, -6.0, 0.0, 6.0, 12.0)
)

private const val GRAPH_POINTS = 160
private const val LABEL_SPACE_DP = 36
private const val KILO = 1000.0

/**
 * A magnitude response on a logarithmic frequency axis, with an optional marked point. Screen
 * readers hear that it is the frequency response of [effect].
 */
@Composable
fun ResponseGraph(
    response: Response,
    effect: String,
    modifier: Modifier = Modifier,
    range: GraphRange = GraphRange(),
    markerHz: Double? = null
) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val locale = currentLocale()
    val description = stringResource(R.string.graph_response, effect)
    Surface(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        shape = CardShape,
        color = colors.surfaceContainer
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(200.dp).padding(16.dp)) {
            val left = LABEL_SPACE_DP.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val width = size.width - left
            fun x(hz: Double) = left + (ln(hz / range.lowHz) / ln(range.highHz / range.lowHz)).toFloat() * width
            fun y(db: Double) =
                ((range.maxDb - db.coerceIn(range.minDb, range.maxDb)) / (range.maxDb - range.minDb)).toFloat() * bottom
            range.gridDb.forEach { db ->
                drawLine(colors.outlineVariant, Offset(left, y(db)), Offset(size.width, y(db)))
                label(measurer, labelStyle, formatTick(db), Offset(0f, y(db)), centreY = true)
            }
            (listOf(range.lowHz) + range.gridHz + range.highHz).forEach { hz ->
                if (hz != range.lowHz && hz != range.highHz) {
                    drawLine(colors.outlineVariant, Offset(x(hz), 0f), Offset(x(hz), bottom))
                }
                label(
                    measurer,
                    labelStyle,
                    formatHzTick(hz, locale),
                    Offset(x(hz), bottom + 4.dp.toPx()),
                    centreX = true
                )
            }
            val path = Path()
            for (i in 0..GRAPH_POINTS) {
                val hz = range.lowHz * (range.highHz / range.lowHz).pow(i.toDouble() / GRAPH_POINTS)
                val point = Offset(x(hz), y(response.gainDb(hz)))
                if (i == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(path, colors.primary, style = Stroke(width = 3.dp.toPx()))
            if (markerHz != null) {
                val point = Offset(x(markerHz), y(response.gainDb(markerHz)))
                drawCircle(colors.primary.copy(alpha = 0.3f), 14.dp.toPx(), point)
                drawCircle(colors.primary, 7.dp.toPx(), point)
            }
        }
    }
}

private fun formatTick(value: Double): String =
    if (value > 0) "+${value.toInt()}" else value.toInt().toString().replace('-', '−')

private fun formatHzTick(hz: Double, locale: Locale): String =
    if (hz >= KILO) String.format(locale, "%.0fk", hz / KILO) else String.format(locale, "%.0f", hz)

internal fun DrawScope.label(
    measurer: TextMeasurer,
    style: TextStyle,
    text: String,
    at: Offset,
    centreX: Boolean = false,
    centreY: Boolean = false
) {
    val layout = measurer.measure(text, style)
    val dx = if (centreX) layout.size.width / 2f else 0f
    val dy = if (centreY) layout.size.height / 2f else 0f
    val x = (at.x - dx).coerceIn(0f, size.width - layout.size.width)
    drawText(layout, topLeft = Offset(x, at.y - dy))
}

/** A short note under the controls: a fact about the effect, not instructions. */
@Composable
fun SupportChip(@StringRes text: Int, ok: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CardShape,
        color = if (ok) colors.primaryContainer else colors.errorContainer,
        contentColor = if (ok) colors.onPrimaryContainer else colors.onErrorContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(if (ok) R.drawable.ic_check else R.drawable.ic_error),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(text), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Puts an effect back to [defaults], the values of the model; the effect stays on or off as it
 * is. Nothing to do while it already holds them.
 */
@Composable
fun <T> ResetEffectButton(current: T, defaults: T, onReset: (T) -> Unit) {
    OutlinedButton(
        onClick = { onReset(defaults) },
        enabled = current != defaults,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(painterResource(R.drawable.ic_restart_alt), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.effect_reset))
    }
}
