package io.github.icenux.ekval.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import io.github.icenux.ekval.R
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.attenuator.AttenuatorScreen
import io.github.icenux.ekval.ui.backup.BackupScreen
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.effects.BassBoostScreen
import io.github.icenux.ekval.ui.effects.BassTunerScreen
import io.github.icenux.ekval.ui.effects.ClarityScreen
import io.github.icenux.ekval.ui.effects.CompressorScreen
import io.github.icenux.ekval.ui.effects.DynamicEqScreen
import io.github.icenux.ekval.ui.effects.EffectsScreen
import io.github.icenux.ekval.ui.effects.EqualLoudnessScreen
import io.github.icenux.ekval.ui.effects.LoudnessScreen
import io.github.icenux.ekval.ui.effects.PanoramaScreen
import io.github.icenux.ekval.ui.effects.ReverbScreen
import io.github.icenux.ekval.ui.effects.VirtualizerScreen
import io.github.icenux.ekval.ui.eq.EqScreen
import io.github.icenux.ekval.ui.eq.iconRes
import io.github.icenux.ekval.ui.help.HelpArticle
import io.github.icenux.ekval.ui.help.HelpArticleScreen
import io.github.icenux.ekval.ui.help.HelpScreen
import io.github.icenux.ekval.ui.help.LocalHelpNavigator
import io.github.icenux.ekval.ui.outputs.OutputsScreen
import io.github.icenux.ekval.ui.presets.PresetsScreen
import io.github.icenux.ekval.ui.settings.AboutScreen
import io.github.icenux.ekval.ui.settings.CompatibilityScreen
import io.github.icenux.ekval.ui.settings.LicencesScreen
import io.github.icenux.ekval.ui.settings.LogScreen
import io.github.icenux.ekval.ui.settings.PermissionsScreen
import io.github.icenux.ekval.ui.settings.ServiceScreen
import io.github.icenux.ekval.ui.settings.SettingsScreen

private enum class Tab(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    EQ(Routes.EQ_TAB, R.string.tab_eq, R.drawable.ic_tune),
    EFFECTS(Routes.EFFECTS_TAB, R.string.tab_effects, R.drawable.ic_graphic_eq),
    OUTPUTS(Routes.OUTPUTS_TAB, R.string.tab_outputs, R.drawable.ic_headphones),
    SETTINGS(Routes.SETTINGS_TAB, R.string.tab_settings, R.drawable.ic_settings)
}

private val topLevelRoutes = setOf(Routes.EQ, Routes.EFFECTS, Routes.OUTPUTS, Routes.SETTINGS)

@Composable
fun EkvalNavigation(viewModel: MainViewModel) {
    val navController = rememberNavController()
    FollowNewIntents(navController)
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    val showBar = destination?.route == null || destination.route in topLevelRoutes
    CompositionLocalProvider(
        LocalHelpNavigator provides { article -> navController.navigate(Routes.helpArticle(article.id)) }
    ) {
        Shell(navController, viewModel, destination, showBar)
    }
}

@Composable
private fun Shell(
    navController: NavHostController,
    viewModel: MainViewModel,
    destination: androidx.navigation.NavDestination?,
    showBar: Boolean
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Every page handles the status bar itself; the bar below handles the navigation bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    for (tab in Tab.entries) {
                        val selected = destination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.openTab(tab.route) },
                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                            label = { Text(stringResource(tab.label)) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.EQ_TAB,
            modifier = Modifier.padding(padding)
        ) {
            eqTab(navController, viewModel)
            navigation(startDestination = Routes.EFFECTS, route = Routes.EFFECTS_TAB) {
                page(Routes.EFFECTS) { EffectsScreen(viewModel, onOpen = { navController.navigate(it) }) }
                page(Routes.PANORAMA) { PanoramaScreen(viewModel, onBack = { navController.popBackStack() }) }
                val back: () -> Unit = { navController.popBackStack() }
                page(Routes.COMPRESSOR) { CompressorScreen(viewModel, back) }
                page(Routes.DYNAMIC_EQ) { DynamicEqScreen(viewModel, back) }
                page(Routes.BASS_TUNER) { BassTunerScreen(viewModel, back) }
                page(Routes.EQUAL_LOUDNESS) { EqualLoudnessScreen(viewModel, back) }
                page(Routes.BASS_BOOST) { BassBoostScreen(viewModel, back) }
                page(Routes.LOUDNESS) { LoudnessScreen(viewModel, back) }
                page(Routes.CLARITY) { ClarityScreen(viewModel, back) }
                page(Routes.REVERB) { ReverbScreen(viewModel, back) }
                page(Routes.VIRTUALIZER) { VirtualizerScreen(viewModel, back) }
            }
            navigation(startDestination = Routes.OUTPUTS, route = Routes.OUTPUTS_TAB) {
                page(Routes.OUTPUTS) { OutputsScreen(viewModel, onOpenEq = { navController.openTab(Routes.EQ_TAB) }) }
            }
            navigation(startDestination = Routes.SETTINGS, route = Routes.SETTINGS_TAB) {
                page(Routes.SETTINGS) { SettingsScreen(viewModel, onOpen = { navController.navigate(it) }) }
                page(Routes.SERVICE) { ServiceScreen(viewModel, onBack = { navController.popBackStack() }) }
                val settingsBack: () -> Unit = { navController.popBackStack() }
                page(Routes.COMPATIBILITY) {
                    CompatibilityScreen(viewModel, settingsBack, onOpenLog = { navController.navigate(Routes.LOG) })
                }
                page(Routes.PERMISSIONS) { PermissionsScreen(settingsBack) }
                page(Routes.LOG) { LogScreen(viewModel, settingsBack) }
                page(Routes.ABOUT) {
                    AboutScreen(settingsBack, onOpenLicences = { navController.navigate(Routes.LICENCES) })
                }
                page(Routes.LICENCES) { LicencesScreen(settingsBack) }
                page(Routes.BACKUP) { BackupScreen(viewModel, onBack = settingsBack) }
                page(Routes.HELP) {
                    HelpScreen(settingsBack, onOpenArticle = { navController.navigate(Routes.helpArticle(it.id)) })
                }
                composable(
                    Routes.HELP_ARTICLE,
                    deepLinks = listOf(navDeepLink { uriPattern = Routes.DEEP_LINK_BASE + Routes.HELP_ARTICLE })
                ) { entry ->
                    HelpArticleScreen(HelpArticle.of(entry.arguments?.getString("id")), settingsBack)
                }
            }
        }
    }
}

private fun NavGraphBuilder.eqTab(navController: NavHostController, viewModel: MainViewModel) {
    navigation(startDestination = Routes.EQ, route = Routes.EQ_TAB) {
        page(Routes.EQ) {
            EqScreen(
                viewModel,
                onOpenAttenuator = { navController.navigate(Routes.ATTENUATOR) },
                onOpenPresets = { navController.navigate(Routes.PRESETS) },
                onOpenCompatibility = { navController.navigate(Routes.COMPATIBILITY) }
            )
        }
        page(Routes.ATTENUATOR) { AttenuatorScreen(viewModel, onBack = { navController.popBackStack() }) }
        page(Routes.PRESETS) { PresetsScreen(viewModel, onBack = { navController.popBackStack() }) }
    }
}

/** A page with a deep link of the same name. */
private fun NavGraphBuilder.page(route: String, content: @Composable () -> Unit) {
    composable(route, deepLinks = listOf(navDeepLink { uriPattern = Routes.DEEP_LINK_BASE + route })) { content() }
}

/** Switches tabs the Material way: one copy of each tab, and each tab comes back where it was left. */
private fun NavHostController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** A link that arrives while the app is open (for example from a notification) opens its page. */
@Composable
private fun FollowNewIntents(navController: NavHostController) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    DisposableEffect(activity, navController) {
        val listener = Consumer<android.content.Intent> { navController.handleDeepLink(it) }
        activity.addOnNewIntentListener(listener)
        onDispose { activity.removeOnNewIntentListener(listener) }
    }
}
