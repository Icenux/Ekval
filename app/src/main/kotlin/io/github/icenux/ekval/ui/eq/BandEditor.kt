package io.github.icenux.ekval.ui.eq

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LabeledSlider
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.formatDb
import io.github.icenux.ekval.ui.formatFrequency
import java.util.Locale

private val gainRange = (-EqLimits.MAX_GAIN_DB).toFloat()..EqLimits.MAX_GAIN_DB.toFloat()

/** Frequency and gain sliders for one band. */
@Composable
private fun NodeSliders(node: EqNode, locale: Locale, onChange: (EqNode) -> Unit) {
    LabeledSlider(
        label = stringResource(R.string.eq_band_frequency),
        valueText = formatFrequency(node.frequencyHz, locale),
        value = frequencyToFraction(node.frequencyHz),
        onValueChange = { onChange(node.copy(frequencyHz = EqLimits.roundFrequency(fractionToFrequency(it)))) },
        valueRange = 0f..1f
    )
    LabeledSlider(
        label = stringResource(R.string.eq_band_gain),
        valueText = formatDb(node.gainDb, locale),
        value = node.gainDb.toFloat(),
        onValueChange = { onChange(node.copy(gainDb = EqLimits.roundGain(it.toDouble()))) },
        valueRange = gainRange
    )
}

/** The selected band: its number, add, delete, reset, and the two sliders. */
@Composable
fun BandCard(
    nodes: List<EqNode>,
    index: Int,
    channelTag: Channel?,
    locale: Locale,
    onChange: (EqNode) -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit
) {
    val node = nodes[index]
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.eq_band_title, index + 1),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.width(8.dp))
            val tag = when (channelTag) {
                null -> stringResource(R.string.eq_stage_post)
                Channel.LEFT -> stringResource(R.string.eq_band_tag_left)
                Channel.RIGHT -> stringResource(R.string.eq_band_tag_right)
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Text(
                    tag,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onAdd, enabled = nodes.size < EqLimits.MAX_NODES) {
                Icon(painterResource(R.drawable.ic_add_circle), stringResource(R.string.eq_band_add))
            }
            IconButton(onClick = onDelete) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.eq_band_delete))
            }
            IconButton(onClick = { onChange(node.copy(gainDb = 0.0)) }, enabled = node.gainDb != 0.0) {
                Icon(painterResource(R.drawable.ic_restart_alt), stringResource(R.string.eq_band_reset))
            }
        }
        NodeSliders(node, locale, onChange)
        Text(
            pluralStringResource(R.plurals.eq_bands_used, EqLimits.MAX_NODES, nodes.size, EqLimits.MAX_NODES),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
    }
}

/** Shown while the post-EQ has no band: the curve is flat. */
@Composable
fun NoBandsCard(onAdd: () -> Unit) {
    SectionCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.eq_no_bands_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.eq_no_bands_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(onClick = onAdd) {
                Icon(painterResource(R.drawable.ic_add_circle), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.eq_band_add))
            }
        }
    }
}

/** The panel for a new band; it refuses once the limit is reached. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBandSheet(used: Int, locale: Locale, onDismiss: () -> Unit, onAdd: (EqNode) -> Unit) {
    var frequency by rememberSaveable { mutableDoubleStateOf(EqLimits.NEW_NODE_HZ) }
    var gain by rememberSaveable { mutableDoubleStateOf(0.0) }
    val full = used >= EqLimits.MAX_NODES
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.eq_new_band_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            NodeSliders(EqNode(frequency, gain), locale) {
                frequency = it.frequencyHz
                gain = it.gainDb
            }
            InfoCard(
                title = pluralStringResource(R.plurals.eq_bands_used, EqLimits.MAX_NODES, used, EqLimits.MAX_NODES),
                text = stringResource(if (full) R.string.eq_bands_full else R.string.eq_bands_room),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = { onAdd(EqNode(frequency, gain)) }, enabled = !full) {
                    Text(stringResource(R.string.eq_band_add))
                }
            }
        }
    }
}
