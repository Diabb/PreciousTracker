package com.example.precioustracker.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.compose.material3.*
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.ambient.AmbientLifecycleObserver
import com.example.precioustracker.notifications.GoalHelper
import com.example.precioustracker.presentation.theme.PreciousTrackerTheme
import dagger.hilt.android.AndroidEntryPoint
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Activité principale gérant le cycle de vie, l'Ambient Mode et la navigation Wear OS.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private lateinit var ambientObserver: AmbientLifecycleObserver
    private val isAmbientMode = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        // Initialisation de l'Ambient Mode (Always-On)
        ambientObserver = AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
            override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                isAmbientMode.value = true
            }
            override fun onExitAmbient() {
                isAmbientMode.value = false
            }
            override fun onUpdateAmbient() {}
        })
        lifecycle.addObserver(ambientObserver)
        
        GoalHelper(this).createNotificationChannel()
        
        setContent { MainContent() }
    }

    @Composable
    private fun MainContent() {
        val viewModel: TrackingViewModel = hiltViewModel()
        val themeMode by viewModel.themeState.collectAsState()
        val navController = rememberSwipeDismissableNavController()
        val isAmbient by isAmbientMode

        PreciousTrackerTheme(theme = themeMode) {
            AppScaffold {
                SwipeDismissableNavHost(navController = navController, startDestination = "tracker") {
                    composable("tracker") {
                        // Optimisation batterie : désactive le ticker UI en mode Ambiant
                        DisposableEffect(isAmbient) {
                            viewModel.setScreenVisible(!isAmbient)
                            onDispose { viewModel.setScreenVisible(false) }
                        }
                        TrackerScreen(
                            viewModel = viewModel,
                            isAmbient = isAmbient,
                            onNavigateToHistory = { navController.navigate("history") },
                            onNavigateToSettings = { navController.navigate("settings") }
                        )
                    }
                    composable("history") {
                        HistoryScreen(
                            viewModel = viewModel, 
                            onNavigateToDetail = { date -> 
                                navController.navigate("history_detail/${date}")
                            },
                            onNavigateToAddManual = {
                                navController.navigate("add_manual")
                            }
                        )
                    }
                    composable("add_manual") {
                        AddManualSessionScreen(
                            viewModel = viewModel,
                            onDone = { navController.popBackStack() }
                        )
                    }
                    composable(
                        route = "history_detail/{date}",
                        arguments = listOf(navArgument("date") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val date = backStackEntry.arguments?.getString("date") ?: ""
                        HistoryDetailScreen(viewModel = viewModel, dateString = date)
                    }
                    composable("settings") {
                        SettingsScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
