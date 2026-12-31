package com.diabb.precioustracker.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.diabb.precioustracker.mobile.core.data.MobileModeStore
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.core.designsystem.isPreciousDarkTheme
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

    @Inject
    lateinit var mobileModeStore: MobileModeStore

    private var pendingSharedApkUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        if (savedInstanceState == null) {
            extractSharedApkUri(intent)?.let { pendingSharedApkUri = it }
        }
        setContent {
            val themeMode by mobileModeStore.themeMode.collectAsStateWithLifecycle()
            val oledBlackEnabled by mobileModeStore.oledBlackEnabled.collectAsStateWithLifecycle()
            val useDark = isPreciousDarkTheme(themeMode)
            LaunchedEffect(useDark) {
                val barStyle = if (useDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            PreciousMobileTheme(themeMode = themeMode, oledBlackEnabled = oledBlackEnabled) {
                MobileAppRoot(
                    mobileModeStore = mobileModeStore,
                    sharedApkUri = pendingSharedApkUri,
                    onSharedApkConsumed = { pendingSharedApkUri = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedApkUri(intent)?.let { pendingSharedApkUri = it }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            repository.requestSync()
        }
    }

    private fun extractSharedApkUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return IntentCompat.getParcelableExtra(
            intent,
            Intent.EXTRA_STREAM,
            Uri::class.java,
        )
    }
}

@Composable
private fun MobileAppRoot(mobileModeStore: MobileModeStore, sharedApkUri: Uri?, onSharedApkConsumed: () -> Unit) {
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* User choice respected; Settings still allows re-enabling later. */ }

    LaunchedEffect(mobileModeStore) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted && !mobileModeStore.hasRequestedLaunchPermissions()) {
                mobileModeStore.markLaunchPermissionsRequested()
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(sharedApkUri) {
        if (sharedApkUri != null) {
            val settingsIndex = TopLevelTabs.indexOfFirst { it.route == SettingsTabKey }
            if (settingsIndex >= 0) {
                selectedTabIndex = settingsIndex
            }
        }
    }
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
            SettingsRoute(
                snackbarHostState = snackbarHostState,
                sharedApkUri = sharedApkUri,
                onSharedApkConsumed = onSharedApkConsumed,
            )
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

    val palette = LocalPreciousMobilePalette.current
    Scaffold(
        containerColor = palette.background,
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
    val palette = LocalPreciousMobilePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
            shape = RoundedCornerShape(999.dp),
            color = if (palette.isDark) palette.surfaceHigh else palette.surface,
            border = BorderStroke(
                1.dp,
                when {
                    palette.isOled -> palette.hairline
                    palette.isDark -> palette.hairline.copy(alpha = 0.55f)
                    else -> palette.hairline.copy(alpha = 0.85f)
                },
            ),
            shadowElevation = when {
                palette.isOled -> 0.dp
                palette.isDark -> 10.dp
                else -> 6.dp
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopLevelTabs.forEachIndexed { index, tab ->
                    val selected = selectedTabIndex == index
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) palette.primaryContainer else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "navPillColor",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) palette.primary else palette.onSurfaceMuted,
                        animationSpec = tween(durationMillis = 180),
                        label = "navContentColor",
                    )
                    val label = stringResource(tab.labelRes)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillColor)
                            .selectable(
                                selected = selected,
                                onClick = { onSelectTab(index) },
                                role = Role.Tab,
                            )
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
