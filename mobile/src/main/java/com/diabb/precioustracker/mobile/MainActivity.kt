package com.diabb.precioustracker.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.history.AddSessionRoute
import com.diabb.precioustracker.mobile.feature.history.DayDetailRoute
import com.diabb.precioustracker.mobile.feature.history.HistoryRoute
import com.diabb.precioustracker.mobile.feature.history.RemoveWearTimeRoute
import com.diabb.precioustracker.mobile.feature.medical.AddSpermTestRoute
import com.diabb.precioustracker.mobile.feature.medical.MedicalRoute
import com.diabb.precioustracker.mobile.feature.settings.SettingsRoute
import com.diabb.precioustracker.mobile.feature.tracker.TrackerRoute
import com.diabb.precioustracker.mobile.navigation.AddSessionKey
import com.diabb.precioustracker.mobile.navigation.AddSpermTestKey
import com.diabb.precioustracker.mobile.navigation.DayDetailKey
import com.diabb.precioustracker.mobile.navigation.HistoryTabKey
import com.diabb.precioustracker.mobile.navigation.MedicalTabKey
import com.diabb.precioustracker.mobile.navigation.MobileRoute
import com.diabb.precioustracker.mobile.navigation.RemoveWearTimeKey
import com.diabb.precioustracker.mobile.navigation.SettingsTabKey
import com.diabb.precioustracker.mobile.navigation.TrackerTabKey
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class TopLevelTab(val route: MobileRoute, val labelRes: Int, val iconRes: Int)

private val TopLevelTabs = listOf(
    TopLevelTab(TrackerTabKey, R.string.nav_tracker, R.drawable.ic_precious),
    TopLevelTab(HistoryTabKey, R.string.nav_history, R.drawable.ic_history),
    TopLevelTab(MedicalTabKey, R.string.nav_medical, R.drawable.ic_science),
    TopLevelTab(SettingsTabKey, R.string.nav_settings, R.drawable.ic_settings),
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var repository: CompanionRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent {
            PreciousMobileTheme {
                MobileAppRoot()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            repository.requestSync()
        }
    }
}

@Composable
private fun MobileAppRoot() {
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val backStacks: Map<MobileRoute, NavBackStack<NavKey>> = TopLevelTabs.associate { tab ->
        tab.route to rememberNavBackStack(tab.route)
    }
    val currentTab = TopLevelTabs[selectedTabIndex].route
    val currentStack = backStacks.getValue(currentTab)
    val currentKey = currentStack.lastOrNull()
    val showBottomBar = TopLevelTabs.any { it.route == currentKey }
    val snackbarHostState = remember { SnackbarHostState() }
    val pushUnique: (NavKey) -> Unit = { key ->
        if (currentStack.lastOrNull() != key) {
            currentStack.add(key)
        }
    }
    val popBack: () -> Unit = {
        if (currentStack.size > 1) {
            currentStack.removeAt(currentStack.lastIndex)
        }
    }
    val onSystemBack: () -> Unit = {
        if (currentStack.size > 1) {
            currentStack.removeAt(currentStack.lastIndex)
        } else if (currentTab != TrackerTabKey) {
            selectedTabIndex = 0
        }
    }

    val provider = entryProvider<NavKey> {
        entry<TrackerTabKey> {
            TrackerRoute(
                snackbarHostState = snackbarHostState,
                onOpenMedical = {
                    selectedTabIndex = TopLevelTabs.indexOfFirst { it.route == MedicalTabKey }
                },
            )
        }
        entry<HistoryTabKey> {
            HistoryRoute(
                snackbarHostState = snackbarHostState,
                onOpenDay = { epochDay -> pushUnique(DayDetailKey(epochDay)) },
                onAddSession = { pushUnique(AddSessionKey(null)) },
            )
        }
        entry<MedicalTabKey> {
            MedicalRoute(
                snackbarHostState = snackbarHostState,
                onAddSpermTest = { pushUnique(AddSpermTestKey()) },
                onEditSpermTest = { id -> pushUnique(AddSpermTestKey(editTestId = id)) },
            )
        }
        entry<SettingsTabKey> {
            SettingsRoute(snackbarHostState = snackbarHostState)
        }
        entry<DayDetailKey> { key ->
            DayDetailRoute(
                epochDay = key.epochDay,
                snackbarHostState = snackbarHostState,
                onBack = popBack,
                onAddSession = { day -> pushUnique(AddSessionKey(day)) },
                onRemoveWearTime = { day -> pushUnique(RemoveWearTimeKey(day)) },
            )
        }
        entry<AddSessionKey> { key ->
            AddSessionRoute(
                initialEpochDay = key.epochDay,
                snackbarHostState = snackbarHostState,
                onBack = popBack,
            )
        }
        entry<RemoveWearTimeKey> { key ->
            RemoveWearTimeRoute(
                epochDay = key.epochDay,
                snackbarHostState = snackbarHostState,
                onBack = popBack,
            )
        }
        entry<AddSpermTestKey> { key ->
            AddSpermTestRoute(
                editTestId = key.editTestId,
                snackbarHostState = snackbarHostState,
                onBack = popBack,
            )
        }
    }

    val decoratedEntries = backStacks.mapValues { (_, stack) ->
        rememberDecoratedNavEntries(
            backStack = stack,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = provider,
        )
    }
    val activeEntries = if (currentTab == TrackerTabKey) {
        decoratedEntries.getValue(TrackerTabKey)
    } else {
        decoratedEntries.getValue(TrackerTabKey) + decoratedEntries.getValue(currentTab)
    }

    Scaffold(
        containerColor = PreciousMobileColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                MobileNavigationBar(
                    selectedTabIndex = selectedTabIndex,
                    onSelectTab = { index -> selectedTabIndex = index },
                )
            }
        },
    ) { innerPadding ->
        NavDisplay(
            entries = activeEntries,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            onBack = onSystemBack,
        )
    }
}

@Composable
private fun MobileNavigationBar(selectedTabIndex: Int, onSelectTab: (Int) -> Unit) {
    NavigationBar(containerColor = PreciousMobileColors.Surface) {
        TopLevelTabs.forEachIndexed { index, tab ->
            NavigationBarItem(
                selected = selectedTabIndex == index,
                onClick = { onSelectTab(index) },
                icon = {
                    Icon(
                        painter = painterResource(tab.iconRes),
                        contentDescription = stringResource(tab.labelRes),
                        modifier = Modifier.size(24.dp),
                    )
                },
                label = { Text(text = stringResource(tab.labelRes)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = PreciousMobileColors.Primary,
                    selectedTextColor = PreciousMobileColors.Primary,
                    indicatorColor = PreciousMobileColors.AmberContainer,
                    unselectedIconColor = PreciousMobileColors.OnSurfaceMuted,
                    unselectedTextColor = PreciousMobileColors.OnSurfaceMuted,
                ),
            )
        }
    }
}
