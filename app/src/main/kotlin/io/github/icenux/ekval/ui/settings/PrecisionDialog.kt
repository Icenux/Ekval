package io.github.icenux.ekval.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.dsp.BandLayout
import io.github.icenux.ekval.data.model.Resolution
import kotlin.math.roundToInt

val Resolution.labelRes: Int
    get() = when (this) {
        Resolution.LOW_DELAY -> R.string.precision_low_delay
        Resolution.BALANCED -> R.string.precision_balanced
        Resolution.PRECISE -> R.string.precision_precise
        Resolution.MOST_PRECISE -> R.string.precision_most_precise
    }

/** Delay and the width of the finest bass step for [this] at [sampleRate]. */
@Composable
fun Resolution.detail(sampleRate: Int): String {
    val block = BandLayout.blockSizeFor(sampleRate, frameDurationMs)
    val delayMs = (block * MILLIS / sampleRate.toDouble()).roundToInt()
    val stepHz = (sampleRate / block.toDouble()).roundToInt()
    return stringResource(R.string.precision_detail, delayMs, stepHz)
}

/**
 * The trade-off between precision in the bass and delay. A longer block resolves the bass in
 * finer steps but delays the sound by about its length, which matters for video and games.
 */
@Composable
fun PrecisionDialog(current: Resolution, sampleRate: Int, onSelect: (Resolution) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.precision_title)) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                Text(
                    stringResource(R.string.precision_explained),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                for (option in Resolution.entries) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == current, role = Role.RadioButton) { onSelect(option) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = option == current, onClick = null)
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(stringResource(option.labelRes), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                option.detail(sampleRate),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
    )
}

private const val MILLIS = 1000.0
