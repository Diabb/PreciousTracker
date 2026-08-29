package com.example.trackerano.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.compose.material3.*
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.example.trackerano.notifications.GoalHelper
import com.example.trackerano.presentation.theme.PreciousTrackerTheme
import dagger.hilt.android.AndroidEntryPoint
import androidx.hilt.navigation.compose.hiltViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        GoalHelper(this).createNotificationChannel()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        
        setContent {
            MainContent()
        }
    }

    @Composable
    private fun MainContent() {
        val viewModel: TrackingViewModel = hiltViewModel()
        val themeMode by viewModel.themeState.collectAsState()
        val navController = rememberSwipeDismissableNavController()

        PreciousTrackerTheme(theme = themeMode) {
            AppScaffold {
                SwipeDismissableNavHost(
                    navController = navController,
                    startDestination = "tracker"
                ) {
                    composable("tracker") {
                        // On réactive le ticker uniquement ici
                        DisposableEffect(Unit) {
                            viewModel.setScreenVisible(true)
                            onDispose { viewModel.setScreenVisible(false) }
                        }
                        TrackerScreen(
                            viewModel = viewModel,
                            onNavigateToHistory = { navController.navigate("history") },
                            onNavigateToSettings = { navController.navigate("settings") }
                        )
                    }
                    composable("history") {
                        HistoryScreen(viewModel = viewModel)
                    }
                    composable("settings") {
                        SettingsScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
