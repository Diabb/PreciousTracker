package com.diabb.precioustracker.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.diabb.precioustracker.notifications.GoalHelper
import com.diabb.precioustracker.notifications.StartReminderScheduler
import com.diabb.precioustracker.presentation.theme.PreciousTrackerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Activité principale gérant le cycle de vie, l'Ambient Mode et la navigation Wear OS.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var goalHelper: GoalHelper
    @Inject lateinit var startReminderScheduler: StartReminderScheduler

    private lateinit var ambientObserver: AmbientLifecycleObserver
    private val isAmbientMode = mutableStateOf(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* résultat ignoré : permission optionnelle */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        ambientObserver = AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
            override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                isAmbientMode.value = true
            }
            override fun onExitAmbient() {
                isAmbientMode.value = false
            }
            override fun onUpdateAmbient() = Unit
        })
        lifecycle.addObserver(ambientObserver)

        goalHelper.createNotificationChannel()

        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        lifecycleScope.launch {
            startReminderScheduler.schedule()
        }

        setContent { MainContent() }
    }

    @Composable
    private fun MainContent() {
        val navController = rememberSwipeDismissableNavController()
        val isAmbient by isAmbientMode

        PreciousTrackerTheme {
            AppScaffold {
                SwipeDismissableNavHost(navController = navController, startDestination = "tracker") {
                    composable("tracker") {
                        val trackerViewModel: TrackerViewModel = hiltViewModel()
                        // Optimisation batterie : désactive le ticker UI en mode Ambiant
                        DisposableEffect(isAmbient) {
                            trackerViewModel.setScreenVisible(!isAmbient)
                            onDispose { trackerViewModel.setScreenVisible(false) }
                        }
                        TrackerScreen(
                            viewModel = trackerViewModel,
                            isAmbient = isAmbient,
                            onNavigateToHistory = { navController.navigate("history") },
                            onNavigateToSettings = { navController.navigate("settings") },
                        )
                    }
                    composable("history") {
                        val historyViewModel: HistoryViewModel = hiltViewModel()
                        HistoryScreen(
                            viewModel = historyViewModel, 
                            isAmbient = isAmbient,
                            onNavigateToDetail = { date -> 
                                navController.navigate("history_detail/${date}")
                            },
                            onAddManual = {
                                navController.navigate("add_manual")
                            },
                        )
                    }
                    composable("add_manual") {
                        val historyViewModel: HistoryViewModel = hiltViewModel()
                        AddManualSessionScreen(
                            viewModel = historyViewModel,
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = "history_detail/{date}",
                        arguments = listOf(navArgument("date") { type = NavType.StringType }),
                    ) { backStackEntry ->
                        val historyViewModel: HistoryViewModel = hiltViewModel()
                        val date = backStackEntry.arguments?.getString("date") ?: ""
                        HistoryDetailScreen(
                            viewModel = historyViewModel, 
                            isAmbient = isAmbient,
                            dateString = date,
                        )
                    }
                    composable("settings") {
                        val settingsViewModel: SettingsViewModel = hiltViewModel()
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onNavigateToMedical = { navController.navigate("medical") },
                        )
                    }
                    composable("medical") {
                        val medicalViewModel: MedicalViewModel = hiltViewModel()
                        MedicalScreen(
                            viewModel = medicalViewModel,
                            onAddTest = { navController.navigate("add_medical") },
                        )
                    }
                    composable("add_medical") {
                        val medicalViewModel: MedicalViewModel = hiltViewModel()
                        AddSpermTestScreen(
                            viewModel = medicalViewModel,
                            onDone = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
