package io.github.icenux.ekval.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.model.ThemeChoice
import io.github.icenux.ekval.meter.canMeterLevels
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.Routes
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading
import io.github.icenux.ekval.ui.components.SwitchRow
import io.github.icenux.ekval.ui.presets.PresetImport
import io.github.icenux.ekval.ui.theme.Palette
import io.github.icenux.ekval.ui.theme.paletteFor

private val selectableThemes = listOf(ThemeChoice.LIGHT, ThemeChoice.AMOLED, ThemeChoice.SAHARA, ThemeChoice.AQUA)

private val ThemeChoice.labelRes: Int
    get() = when (this) {
        ThemeChoice.SYSTEM -> R.string.theme_system
        ThemeChoice.LIGHT -> R.string.theme_light
        ThemeChoice.AMOLED -> R.string.theme_amoled
        ThemeChoice.SAHARA -> R.string.theme_sahara
        ThemeChoice.AQUA -> R.string.theme_aqua
    }

@Composable
fun SettingsScreen(viewModel: MainViewModel, onOpen: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var choosingLanguage by rememberSaveable { mutableStateOf(false) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: Settings()
    val systemDark = isSystemInDarkTheme()
    var choosingPrecision by rememberSaveable { mutableStateOf(false) }
    var importResult by rememberSaveable(stateSaver = ImportResultSaver) { mutableStateOf<ImportResult?>(null) }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importPreset(uri) { importResult = ImportResult.of(it) }
    }
    // With "follow system" the card of the theme in use is marked.
    val shown = if (current.theme == ThemeChoice.SYSTEM) {
        if (systemDark) ThemeChoice.AMOLED else ThemeChoice.LIGHT
    } else {
        current.theme
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            stringResource(R.string.tab_settings),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
        )
        SectionHeading(stringResource(R.string.settings_appearance))
        Row(
            // On a tablet four stretched cards would be huge; they keep a phone-like width.
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (theme in selectableThemes) {
                ThemeCard(
                    palette = paletteFor(theme, systemDark),
                    label = stringResource(theme.labelRes),
                    selected = theme == shown,
                    onClick = { viewModel.updateSettings { it.copy(theme = theme) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        SectionCard {
            SwitchRow(
                title = stringResource(R.string.theme_system),
                subtitle = stringResource(R.string.theme_system_subtitle),
                checked = current.theme == ThemeChoice.SYSTEM,
                onCheckedChange = { follow ->
                    viewModel.updateSettings { it.copy(theme = if (follow) ThemeChoice.SYSTEM else shown) }
                },
                icon = R.drawable.ic_light_mode
            )
        }
        SectionHeading(stringResource(R.string.settings_sound))
        SectionCard {
            val sampleRate = remember { viewModel.currentSpec().sampleRate }
            LinkRow(
                title = stringResource(R.string.precision_title),
                subtitle = stringResource(current.resolution.labelRes) + " · " + current.resolution.detail(sampleRate),
                icon = R.drawable.ic_tune,
                onClick = { choosingPrecision = true }
            )
            if (choosingPrecision) {
                PrecisionDialog(
                    current = current.resolution,
                    sampleRate = sampleRate,
                    onSelect = { choice -> viewModel.updateSettings { it.copy(resolution = choice) } },
                    onDismiss = { choosingPrecision = false }
                )
            }
            LevelMeterSwitch(viewModel, current.levelMeter)
            LinkRow(
                title = stringResource(R.string.settings_import_preset),
                subtitle = stringResource(R.string.settings_import_preset_text),
                icon = R.drawable.ic_download,
                onClick = {
                    importPicker.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                }
            )
        }
        importResult?.let { ImportResultDialog(it, onDismiss = { importResult = null }) }
        SectionHeading(stringResource(R.string.settings_app))
        SectionCard {
            LinkRow(
                title = stringResource(R.string.service_page_title),
                subtitle = stringResource(R.string.service_page_subtitle),
                icon = R.drawable.ic_power_settings_new,
                onClick = { onOpen(Routes.SERVICE) }
            )
            LinkRow(
                title = stringResource(R.string.language_title),
                subtitle = languageName(context),
                icon = R.drawable.ic_language,
                onClick = { choosingLanguage = true }
            )
            if (choosingLanguage) LanguageDialog(onDismiss = { choosingLanguage = false })
            LinkRow(
                title = stringResource(R.string.backup_title),
                subtitle = stringResource(R.string.backup_subtitle),
                icon = R.drawable.ic_cloud,
                onClick = { onOpen(Routes.BACKUP) }
            )
        }
        SectionHeading(stringResource(R.string.settings_troubleshooting))
        SectionCard {
            LinkRow(
                title = stringResource(R.string.compat_title),
                subtitle = stringResource(R.string.compat_subtitle),
                icon = R.drawable.ic_check,
                onClick = { onOpen(Routes.COMPATIBILITY) }
            )
            LinkRow(
                title = stringResource(R.string.permissions_title),
                subtitle = stringResource(R.string.permissions_subtitle),
                icon = R.drawable.ic_notifications,
                onClick = { onOpen(Routes.PERMISSIONS) }
            )
            LinkRow(
                title = stringResource(R.string.log_title),
                subtitle = stringResource(R.string.log_subtitle),
                icon = R.drawable.ic_info,
                onClick = { onOpen(Routes.LOG) }
            )
        }
        SectionHeading(stringResource(R.string.settings_about))
        SectionCard {
            LinkRow(
                title = stringResource(R.string.help_title),
                subtitle = stringResource(R.string.help_subtitle),
                icon = R.drawable.ic_help,
                onClick = { onOpen(Routes.HELP) }
            )
            LinkRow(
                title = stringResource(R.string.about_title),
                subtitle = stringResource(R.string.about_subtitle),
                icon = R.drawable.ic_info,
                onClick = { onOpen(Routes.ABOUT) }
            )
        }
    }
}

private const val OPAQUE = 0xFF000000

private fun Int.asColor() = Color(OPAQUE or toLong())

/** A small picture of a theme: its background, a curve on a card, and the two accent colours. */
@Composable
private fun ThemeCard(palette: Palette, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(shape)
                .background(palette.background.asColor())
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) colors.primary else colors.outlineVariant,
                    shape = shape
                )
                .padding(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.surfaceHigh.asColor())
                ) {
                    val path = Path().apply {
                        moveTo(size.width * 0.1f, size.height * 0.6f)
                        cubicTo(
                            size.width * 0.35f,
                            size.height * 0.1f,
                            size.width * 0.6f,
                            size.height * 0.9f,
                            size.width * 0.9f,
                            size.height * 0.4f
                        )
                    }
                    drawPath(path, palette.primary.asColor(), style = Stroke(width = 2.dp.toPx()))
                }
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                        .background(palette.primaryContainer.asColor())
                )
                Box(
                    Modifier.fillMaxWidth(0.6f).height(8.dp).clip(CircleShape)
                        .background(palette.secondary.asColor())
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/**
 * What the dialog after an import shows: the name of the added preset, or why nothing changed.
 * Only this is kept across a rotation, not the preset itself.
 */
private data class ImportResult(val added: String?, val newer: Boolean) {
    companion object {
        fun of(result: PresetImport) = ImportResult(
            added = (result as? PresetImport.Added)?.preset?.name,
            newer = result == PresetImport.Newer
        )
    }
}

private val ImportResultSaver = Saver<ImportResult?, ArrayList<Any>>(
    save = { result -> result?.let { arrayListOf(it.added.orEmpty(), it.added != null, it.newer) } },
    restore = { saved -> ImportResult((saved[0] as String).takeIf { saved[1] as Boolean }, saved[2] as Boolean) }
)

/** What came of importing a preset file: where it went, or why nothing changed. */
@Composable
private fun ImportResultDialog(result: ImportResult, onDismiss: () -> Unit) {
    val (title, text) = when {
        result.added != null ->
            stringResource(R.string.preset_imported, result.added) to
                stringResource(R.string.preset_imported_text)

        result.newer -> stringResource(R.string.preset_import_failed) to
            stringResource(R.string.preset_import_newer)

        else ->
            stringResource(R.string.preset_import_failed) to stringResource(R.string.preset_import_invalid)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painterResource(if (result.added != null) R.drawable.ic_check else R.drawable.ic_error),
                contentDescription = null
            )
        },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } }
    )
}

/**
 * The level meter's switch; turning it on asks for the microphone permission the meter needs.
 * Without the permission, after a refusal or when it was taken back, a card says why the meter is
 * off and leads to the app's system settings, where it is granted.
 */
@Composable
private fun LevelMeterSwitch(viewModel: MainViewModel, on: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var canMeter by remember { mutableStateOf(context.canMeterLevels()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    // The permission can be taken away in the system settings; look again whenever the page returns.
    LifecycleResumeEffect(Unit) {
        canMeter = context.canMeterLevels()
        onPauseOrDispose {}
    }
    val askMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canMeter = granted
        refused = !granted
        if (granted) viewModel.updateSettings { it.copy(levelMeter = true) }
    }
    SwitchRow(
        title = stringResource(R.string.settings_level_meter),
        subtitle = stringResource(R.string.settings_level_meter_text),
        checked = on && canMeter,
        onCheckedChange = { turnOn ->
            when {
                !turnOn -> viewModel.updateSettings { it.copy(levelMeter = false) }
                canMeter -> viewModel.updateSettings { it.copy(levelMeter = true) }
                else -> askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        icon = R.drawable.ic_graphic_eq
    )
    if (!canMeter && (refused || on)) {
        InfoCard(
            title = stringResource(R.string.meter_denied_title),
            text = stringResource(R.string.meter_denied_text),
            icon = R.drawable.ic_graphic_eq,
            actionLabel = stringResource(R.string.permissions_open),
            onAction = { context.openAppSettings() },
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}
