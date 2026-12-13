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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.Routes
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading
import io.github.icenux.ekval.ui.eq.outputTitle

/** The Effects tab: every effect besides the EQ, grouped as in the design. */
@Composable
fun EffectsScreen(viewModel: MainViewModel, onOpen: (String) -> Unit) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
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
        SectionHeading(stringResource(R.string.effects_group_space))
        SectionCard {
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
