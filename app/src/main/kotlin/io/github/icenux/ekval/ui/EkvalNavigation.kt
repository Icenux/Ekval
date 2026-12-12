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
import io.github.icenux.ekval.ui.components.EmptyState
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.eq.EqScreen
import io.github.icenux.ekval.ui.eq.iconRes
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
                page(Routes.EFFECTS) { EffectsPlaceholder() }
            }
            navigation(startDestination = Routes.OUTPUTS, route = Routes.OUTPUTS_TAB) {
                page(Routes.OUTPUTS) { OutputsPlaceholder(viewModel) }
            }
            navigation(startDestination = Routes.SETTINGS, route = Routes.SETTINGS_TAB) {
                page(Routes.SETTINGS) {
                    SettingsScreen(viewModel, onOpenService = { navController.navigate(Routes.SERVICE) })
                }
                page(Routes.SERVICE) { ServiceScreen(viewModel, onBack = { navController.popBackStack() }) }
            }
        }
    }
}

private fun NavGraphBuilder.eqTab(navController: NavHostController, viewModel: MainViewModel) {
    navigation(startDestination = Routes.EQ, route = Routes.EQ_TAB) {
        page(Routes.EQ) {
            EqScreen(viewModel, onOpenAttenuator = { navController.navigate(Routes.ATTENUATOR) })
        }
        page(Routes.ATTENUATOR) { AttenuatorScreen(viewModel, onBack = { navController.popBackStack() }) }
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

@Composable
private fun TabPage(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
        )
        content()
    }
}

@Composable
private fun EffectsPlaceholder() {
    TabPage(R.string.tab_effects) {
        EmptyState(
            icon = R.drawable.ic_graphic_eq,
            title = stringResource(R.string.effects_empty_title),
            text = stringResource(R.string.effects_empty_text)
        )
    }
}

@Composable
private fun OutputsPlaceholder(viewModel: MainViewModel) {
    val output by viewModel.output.collectAsStateWithLifecycle()
    TabPage(R.string.tab_outputs) {
        InfoCard(
            title = stringResource(R.string.outputs_current, stringResource(output.labelRes)),
            text = stringResource(R.string.outputs_empty_text),
            icon = output.iconRes
        )
    }
}
