package com.diabb.precioustracker

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.PagerDefaults
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.navigation3.rememberSwipeDismissableSceneStrategy
import com.diabb.precioustracker.core.data.PreferencesStore
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.feature.history.AddSessionRoute
import com.diabb.precioustracker.feature.history.DayDetailRoute
import com.diabb.precioustracker.feature.history.HistoryRoute
import com.diabb.precioustracker.feature.history.RemoveWearTimeRoute
import com.diabb.precioustracker.feature.hub.MoreRoute
import com.diabb.precioustracker.feature.medical.AddSpermTestRoute
import com.diabb.precioustracker.feature.medical.MedicalRoute
import com.diabb.precioustracker.feature.settings.SettingsRoute
import com.diabb.precioustracker.feature.tracker.TrackerRoute
import com.diabb.precioustracker.navigation.AddSessionNavKey
import com.diabb.precioustracker.navigation.AddSpermTestNavKey
import com.diabb.precioustracker.navigation.DayDetailNavKey
import com.diabb.precioustracker.navigation.HomeRoute
import com.diabb.precioustracker.navigation.MedicalNavKey
import com.diabb.precioustracker.navigation.RemoveWearTimeNavKey
import com.diabb.precioustracker.navigation.SettingsNavKey
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private const val HOME_PAGE_COUNT = 3
private const val PAGE_TRACKER = 0
private const val PAGE_HISTORY = 1
private const val PAGE_MORE = 2
private const val PAGER_BEYOND_VIEWPORT_COUNT = 0
private const val PAGER_SNAP_THRESHOLD = 0.2f
private const val PAGER_SNAP_STIFFNESS = 3600f

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var preferencesStore: PreferencesStore

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            PreciousAppRoot(preferencesStore = preferencesStore)
        }
    }

    companion object {
        fun createLaunchIntent(context: Context): Intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
    }
}

@Composable
private fun PreciousAppRoot(preferencesStore: PreferencesStore) {
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* User choice respected; Settings still allows re-enabling later. */ }

    LaunchedEffect(preferencesStore) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted && !preferencesStore.hasRequestedLaunchPermissions()) {
            preferencesStore.markLaunchPermissionsRequested()
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val backStack = rememberNavBackStack(HomeRoute)
    val swipeDismissableSceneStrategy = rememberSwipeDismissableSceneStrategy<NavKey>()
    val pushUnique: (NavKey) -> Unit = { key ->
        if (backStack.lastOrNull() != key) {
            backStack.add(key)
        }
    }

    PreciousTheme {
        AppScaffold {
            NavDisplay(
                backStack = backStack,
                onBack = {
                    if (backStack.size > 1) {
                        backStack.removeAt(backStack.lastIndex)
                    }
                },
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                sceneStrategies = listOf(swipeDismissableSceneStrategy),
                entryProvider = entryProvider {
                    entry<HomeRoute> {
                        HomePagerScreen(
                            onOpenDay = { date -> pushUnique(DayDetailNavKey(date.toString())) },
                            onAddSession = { pushUnique(AddSessionNavKey) },
                            onOpenMedical = { pushUnique(MedicalNavKey) },
                            onOpenSettings = { pushUnique(SettingsNavKey) },
                        )
                    }
                    entry<DayDetailNavKey> { key ->
                        DayDetailRoute(
                            dateIso = key.dateIso,
                            onRemoveWearTime = { pushUnique(RemoveWearTimeNavKey(key.dateIso)) },
                        )
                    }
                    entry<RemoveWearTimeNavKey> { key ->
                        RemoveWearTimeRoute(
                            dateIso = key.dateIso,
                            onFinished = {
                                if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                            },
                        )
                    }
                    entry<AddSessionNavKey> {
                        AddSessionRoute(
                            onFinished = {
                                if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                            },
                        )
                    }
                    entry<MedicalNavKey> {
                        MedicalRoute(
                            onAddTest = { pushUnique(AddSpermTestNavKey()) },
                            onEditTest = { id -> pushUnique(AddSpermTestNavKey(editTestId = id)) },
                        )
                    }
                    entry<AddSpermTestNavKey> { key ->
                        AddSpermTestRoute(
                            editTestId = key.editTestId,
                            onFinished = {
                                if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                            },
                        )
                    }
                    entry<SettingsNavKey> {
                        SettingsRoute()
                    }
                },
            )
        }
    }
}

@Composable
private fun HomePagerScreen(onOpenDay: (java.time.LocalDate) -> Unit, onAddSession: () -> Unit, onOpenMedical: () -> Unit, onOpenSettings: () -> Unit) {
    val pagerState = rememberPagerState(initialPage = PAGE_TRACKER) { HOME_PAGE_COUNT }
    val flingBehavior = PagerDefaults.snapFlingBehavior(
        state = pagerState,
        snapPositionalThreshold = PAGER_SNAP_THRESHOLD,
        snapAnimationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = PAGER_SNAP_STIFFNESS,
        ),
    )

    HorizontalPagerScaffold(
        pagerState = pagerState,
        pageIndicatorAnimationSpec = PagerScaffoldDefaults.FadeOutAnimationSpec,
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = PAGER_BEYOND_VIEWPORT_COUNT,
            flingBehavior = flingBehavior,
            key = { it },
        ) { page ->
            AnimatedPage(pageIndex = page, pagerState = pagerState) {
                when (page) {
                    PAGE_TRACKER -> TrackerRoute()
                    PAGE_HISTORY -> HistoryRoute(
                        onOpenDay = onOpenDay,
                        onAddSession = onAddSession,
                    )
                    PAGE_MORE -> MoreRoute(
                        onOpenMedical = onOpenMedical,
                        onOpenSettings = onOpenSettings,
                    )
                }
            }
        }
    }
}
