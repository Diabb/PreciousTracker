package com.diabb.precioustracker.mobile

import android.os.Build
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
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
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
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
    val backStack = rememberNavBackStack(TrackerTabKey)
    val currentKey = backStack.lastOrNull()
    val showBottomBar = TopLevelTabs.any { it.route == currentKey }

    Scaffold(
        containerColor = PreciousMobileColors.Background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = PreciousMobileColors.Surface) {
                    TopLevelTabs.forEach { tab ->
                        val selected = currentKey == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentKey != tab.route) {
                                    backStack.clear()
                                    backStack.add(tab.route)
                                }
                            },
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
        },
    ) { innerPadding ->
        NavDisplay(
            backStack = backStack,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            onBack = {
                if (backStack.size > 1) {
                    backStack.removeAt(backStack.lastIndex)
                }
            },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = { key ->
                when (key) {
                    TrackerTabKey -> NavEntry(key) {
                        TrackerRoute(
                            onOpenMedical = {
                                backStack.clear()
                                backStack.add(MedicalTabKey)
                            },
                        )
                    }
                    HistoryTabKey -> NavEntry(key) {
                        HistoryRoute(
                            onOpenDay = { epochDay -> backStack.add(DayDetailKey(epochDay)) },
                            onAddSession = { backStack.add(AddSessionKey(null)) },
                        )
                    }
                    MedicalTabKey -> NavEntry(key) {
                        MedicalRoute(
                            onAddSpermTest = { backStack.add(AddSpermTestKey()) },
                            onEditSpermTest = { id -> backStack.add(AddSpermTestKey(editTestId = id)) },
                        )
                    }
                    SettingsTabKey -> NavEntry(key) { SettingsRoute() }
                    is DayDetailKey -> NavEntry(key) {
                        DayDetailRoute(
                            epochDay = key.epochDay,
                            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                            onAddSession = { day -> backStack.add(AddSessionKey(day)) },
                            onRemoveWearTime = { day -> backStack.add(RemoveWearTimeKey(day)) },
                        )
                    }
                    is AddSessionKey -> NavEntry(key) {
                        AddSessionRoute(
                            initialEpochDay = key.epochDay,
                            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                        )
                    }
                    is RemoveWearTimeKey -> NavEntry(key) {
                        RemoveWearTimeRoute(
                            epochDay = key.epochDay,
                            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                        )
                    }
                    is AddSpermTestKey -> NavEntry(key) {
                        AddSpermTestRoute(
                            editTestId = key.editTestId,
                            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                        )
                    }
                    else -> NavEntry(key) { TrackerRoute() }
                }
            },
        )
    }
}
