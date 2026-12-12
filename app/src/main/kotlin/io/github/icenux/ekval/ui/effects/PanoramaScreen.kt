package io.github.icenux.ekval.ui.effects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.LabeledSlider
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SubPage
import kotlin.math.roundToInt

@Composable
fun PanoramaScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val balance = profile.balance
    fun setBalance(value: Double) = viewModel.editProfile { it.copy(balance = Balance.round(value)) }

    SubPage(title = stringResource(R.string.panorama_title), onBack = onBack) { modifier ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.panorama_description),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SectionCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.panorama_left_level, Balance.leftPercent(balance)),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(Balance.positionLabel(balance)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(R.string.panorama_right_level, Balance.rightPercent(balance)),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                LabeledSlider(
                    label = stringResource(R.string.panorama_slider),
                    valueText = Balance.shortText(
                        balance,
                        stringResource(R.string.panorama_left_short),
                        stringResource(R.string.panorama_right_short)
                    ),
                    value = balance.toFloat(),
                    onValueChange = { setBalance(it.toDouble()) },
                    valueRange = -1f..1f
                )
            }
            OutlinedButton(
                onClick = { setBalance(0.0) },
                enabled = balance != 0.0,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
            ) {
                Icon(
                    painterResource(R.drawable.ic_center_focus),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.panorama_reset))
            }
        }
    }
}

/** Formatting and rounding of the balance position (-1 left only … 0 centre … 1 right only). */
object Balance {
    private const val PERCENT = 100

    fun round(value: Double): Double = (value.coerceIn(-1.0, 1.0) * PERCENT).roundToInt() / PERCENT.toDouble()

    /** Level of the left channel in percent: only the side the slider moves away from is lowered. */
    fun leftPercent(balance: Double): Int = ((1.0 - balance.coerceAtLeast(0.0)) * PERCENT).roundToInt()

    fun rightPercent(balance: Double): Int = ((1.0 + balance.coerceAtMost(0.0)) * PERCENT).roundToInt()

    fun positionLabel(balance: Double): Int = when {
        balance < 0.0 -> R.string.panorama_to_left
        balance > 0.0 -> R.string.panorama_to_right
        else -> R.string.panorama_centre
    }

    /** "0" in the centre, otherwise the side and how far, for example "L 20". */
    fun shortText(balance: Double, left: String, right: String): String {
        val amount = (kotlin.math.abs(balance) * PERCENT).roundToInt()
        return when {
            amount == 0 -> "0"
            balance < 0.0 -> "$left $amount"
            else -> "$right $amount"
        }
    }
}
