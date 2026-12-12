package io.github.icenux.ekval.ui.eq

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.audio.engine.BackendState
import io.github.icenux.ekval.data.autoeq.ImportError
import io.github.icenux.ekval.data.model.Channel
import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.CardShape
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.formatDb
import io.github.icenux.ekval.ui.theme.LocalPreEqColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

@Composable
fun EqScreen(
    viewModel: MainViewModel,
    onOpenAttenuator: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenPresets: () -> Unit,
    onOpenCatalog: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val backend by viewModel.backend.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val config by viewModel.engineConfig.collectAsStateWithLifecycle()
    val current = settings ?: Settings()

    var stage by rememberSaveable { mutableStateOf(Stage.POST) }
    var channel by rememberSaveable { mutableStateOf(Channel.LEFT) }
    var selected by rememberSaveable { mutableIntStateOf(0) }

    val postEq = profile.postEq
    val activeChannel = if (postEq.linked) Channel.LEFT else channel
    val nodes = postEq.bandNodesFor(activeChannel)
    val selectedIndex = selected.coerceIn(0, nodes.lastIndex)
    val locale = LocalConfiguration.current.locales[0]

    fun setGain(index: Int, gainDb: Double) {
        viewModel.editProfile { it.copy(postEq = it.postEq.withBandGain(activeChannel, index, gainDb)) }
        selected = index
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MainSwitchHeader(viewModel, current, output, backend, onOpenPresets)
        if (current.enabled && backend.hasFailure) {
            InfoCard(
                title = stringResource(R.string.eq_not_attached_title),
                text = stringResource(R.string.eq_not_attached_text),
                icon = R.drawable.ic_error,
                error = true
            )
        }
        GraphCard(
            model = GraphModel(
                config = config,
                splitChannels = !postEq.linked,
                showCorrection = stage == Stage.PRE,
                nodes = if (stage == Stage.POST) nodes else emptyList(),
                selected = selectedIndex
            ),
            editable = stage == Stage.POST,
            onSelect = { selected = it },
            onMove = { index, node ->
                // Bands sit at fixed frequencies; dragging only changes the gain.
                setGain(index, node.gainDb)
                index
            }
        )
        StageSelector(
            stage = stage,
            onStage = { stage = it },
            linked = postEq.linked,
            onLinkedChange = { linked ->
                viewModel.editProfile {
                    it.copy(postEq = if (linked) it.postEq.relinked() else it.postEq.unlinked())
                }
                channel = Channel.LEFT
            }
        )
        when (stage) {
            Stage.PRE -> PreEqStage(viewModel, profile, onOpenPreview, onOpenCatalog)

            Stage.POST -> {
                if (!postEq.linked) ChannelSelector(channel) { channel = it }
                GraphicEqCard(
                    bands = postEq.bands,
                    gains = nodes.map { it.gainDb },
                    selected = selectedIndex,
                    channelTag = if (postEq.linked) null else activeChannel,
                    locale = locale,
                    onBands = { set ->
                        // Keep the selection on the band nearest to the one selected before.
                        val previous = postEq.bands.frequencies[selectedIndex]
                        selected = set.frequencies.indices.minBy { abs(ln(set.frequencies[it] / previous)) }
                        viewModel.editProfile { it.copy(postEq = it.postEq.copy(bands = set)) }
                    },
                    onSelect = { selected = it },
                    onGain = ::setGain,
                    onFlatten = { viewModel.editProfile { it.copy(postEq = it.postEq.flattened()) } }
                )
            }
        }
        AttenuatorRow(profile, config.attenuationDb, locale, onOpenAttenuator)
        Spacer(Modifier.size(8.dp))
    }
}

@Composable
private fun MainSwitchHeader(
    viewModel: MainViewModel,
    settings: Settings,
    output: OutputType,
    backend: BackendState,
    onOpenPresets: () -> Unit
) {
    val context = LocalContext.current
    var explain by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // The effect works without the permission; only the notification stays hidden.
        viewModel.setEnabled(true)
    }
    val onToggle: (Boolean) -> Unit = { on ->
        when {
            !on -> viewModel.setEnabled(false)
            context.hasNotificationPermission() || settings.notificationsAsked -> viewModel.setEnabled(true)
            else -> explain = true
        }
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(output.labelRes), style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(output.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    engineStatus(settings.enabled, backend),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onOpenPresets) {
            Icon(painterResource(R.drawable.ic_bookmark), stringResource(R.string.presets_title))
        }
        Spacer(Modifier.width(8.dp))
        val switchLabel = stringResource(R.string.main_switch)
        Switch(
            checked = settings.enabled,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = switchLabel }
        )
    }
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            icon = { Icon(painterResource(R.drawable.ic_notifications), contentDescription = null) },
            title = { Text(stringResource(R.string.notifications_title)) },
            text = { Text(stringResource(R.string.notifications_text)) },
            confirmButton = {
                TextButton(onClick = {
                    explain = false
                    viewModel.updateSettings { it.copy(notificationsAsked = true) }
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text(stringResource(R.string.action_continue)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    explain = false
                    viewModel.updateSettings { it.copy(notificationsAsked = true) }
                    viewModel.setEnabled(true)
                }) { Text(stringResource(R.string.action_not_now)) }
            }
        )
    }
}

private fun Context.hasNotificationPermission(): Boolean =
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

val OutputType.iconRes: Int
    get() = when (this) {
        OutputType.SPEAKER -> R.drawable.ic_speaker
        OutputType.WIRED -> R.drawable.ic_headphones
        OutputType.USB -> R.drawable.ic_usb
        OutputType.BLUETOOTH -> R.drawable.ic_bluetooth
    }

@Composable
fun engineStatus(enabled: Boolean, backend: BackendState): String = when {
    !enabled -> stringResource(R.string.engine_off)
    backend.hasFailure -> stringResource(R.string.engine_failed_short)
    backend.attachedCount == 0 -> stringResource(R.string.engine_waiting)
    else -> pluralStringResource(R.plurals.engine_sessions, backend.attachedCount, backend.attachedCount)
}

@Composable
private fun GraphCard(model: GraphModel, editable: Boolean, onSelect: (Int) -> Unit, onMove: (Int, EqNode) -> Int) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.eq_graph_description)
    Surface(shape = CardShape, color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        EqGraph(
            model = model,
            colors = GraphColors(
                result = colors.primary,
                correction = LocalPreEqColors.current.color,
                node = colors.primary,
                selectedHalo = colors.primary.copy(alpha = 0.25f),
                grid = colors.outlineVariant,
                label = colors.onSurfaceVariant
            ),
            editable = editable,
            onSelect = onSelect,
            onMove = onMove,
            modifier = Modifier
                .padding(vertical = 8.dp)
                .semantics { contentDescription = description }
        )
    }
}

@Composable
private fun StageSelector(stage: Stage, onStage: (Stage) -> Unit, linked: Boolean, onLinkedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
            Stage.entries.forEachIndexed { i, entry ->
                SegmentedButton(
                    selected = stage == entry,
                    onClick = { onStage(entry) },
                    shape = SegmentedButtonDefaults.itemShape(i, Stage.entries.size)
                ) {
                    Text(stringResource(if (entry == Stage.PRE) R.string.eq_stage_pre else R.string.eq_stage_post))
                }
            }
        }
        if (stage == Stage.POST) {
            FilledTonalIconToggleButton(checked = !linked, onCheckedChange = { onLinkedChange(!it) }) {
                Icon(
                    painterResource(if (linked) R.drawable.ic_link else R.drawable.ic_link_off),
                    contentDescription = stringResource(
                        if (linked) R.string.eq_split_channels else R.string.eq_link_channels
                    )
                )
            }
        }
    }
}

@Composable
private fun ChannelSelector(channel: Channel, onChannel: (Channel) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        Channel.entries.forEachIndexed { i, entry ->
            SegmentedButton(
                selected = channel == entry,
                onClick = { onChannel(entry) },
                shape = SegmentedButtonDefaults.itemShape(i, Channel.entries.size)
            ) {
                Text(stringResource(if (entry == Channel.LEFT) R.string.eq_channel_left else R.string.eq_channel_right))
            }
        }
    }
}

/** The pre-EQ stage: the headphone correction and how to import one. */
@Composable
private fun PreEqStage(
    viewModel: MainViewModel,
    profile: Profile,
    onOpenPreview: () -> Unit,
    onOpenCatalog: () -> Unit
) {
    val importError by viewModel.importError.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importCorrection(uri, onOpenPreview)
    }
    importError?.let { error ->
        InfoCard(
            title = stringResource(R.string.import_failed),
            text = stringResource(error.messageRes),
            icon = R.drawable.ic_error,
            error = true
        )
    }
    PreEqContent(
        profile,
        onEnabled = { enabled ->
            viewModel.editProfile { p -> p.copy(correction = p.correction?.copy(enabled = enabled)) }
        },
        onImport = {
            viewModel.importError.value = null
            picker.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
        },
        onCatalog = onOpenCatalog
    )
}

@Composable
private fun PreEqContent(profile: Profile, onEnabled: (Boolean) -> Unit, onImport: () -> Unit, onCatalog: () -> Unit) {
    val correction = profile.correction
    if (correction == null) {
        InfoCard(
            title = stringResource(R.string.eq_pre_empty_title),
            text = stringResource(R.string.eq_pre_empty_text),
            icon = R.drawable.ic_headphones
        )
        CorrectionActions(onImport, onCatalog)
        return
    }
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.ic_headphones), contentDescription = null)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(correction.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        when (correction.source) {
                            is CorrectionSource.Graphic -> R.string.eq_pre_source_graphic
                            is CorrectionSource.Parametric -> R.string.eq_pre_source_parametric
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val label = stringResource(R.string.eq_pre_enabled)
            Switch(
                checked = correction.enabled,
                onCheckedChange = onEnabled,
                modifier = Modifier.semantics { contentDescription = label }
            )
        }
    }
    CorrectionActions(onImport, onCatalog)
    InfoCard(title = stringResource(R.string.eq_pre_info_title), text = stringResource(R.string.eq_pre_info_text))
}

/** Ways to get a headphone correction into the pre-EQ. */
@Composable
private fun CorrectionActions(onImport: () -> Unit, onCatalog: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = onCatalog, modifier = Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.catalog_open))
        }
        OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.ic_upload), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.import_file))
        }
    }
}

val ImportError.messageRes: Int
    get() = when (this) {
        ImportError.EMPTY_OR_TOO_LARGE -> R.string.import_error_empty
        ImportError.UNKNOWN_FORMAT -> R.string.import_error_format
        ImportError.BAD_VALUE -> R.string.import_error_value
    }

@Composable
private fun AttenuatorRow(profile: Profile, attenuationDb: Double, locale: Locale, onClick: () -> Unit) {
    val mode = stringResource(
        if (profile.attenuator.automatic) R.string.attenuator_mode_auto else R.string.attenuator_mode_manual
    )
    Surface(shape = CardShape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(R.drawable.ic_volume_down), contentDescription = null)
            Spacer(Modifier.width(16.dp))
            Text(
                stringResource(R.string.attenuator_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(R.string.attenuator_summary, mode, formatDb(attenuationDb, locale)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
