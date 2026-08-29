package com.example.trackerano.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.compose.foundation.pager.VerticalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.SwipeToDismissBox
import androidx.wear.compose.foundation.rememberSwipeToDismissBoxState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.VerticalPageIndicator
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
        
        val pagerState = rememberPagerState(pageCount = { 3 }) // 0: Tracker, 1: History, 2: Settings
        val swipeState = rememberSwipeToDismissBoxState()

        PreciousTrackerTheme(theme = themeMode) {
            AppScaffold(containerColor = MaterialTheme.colorScheme.background) {
                SwipeToDismissBox(
                    state = swipeState,
                    onDismissed = {
                        finish()
                    }
                ) { isBackground ->
                    if (!isBackground) {
                        VerticalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            userScrollEnabled = true,
                            beyondViewportPageCount = 1
                        ) { page ->
                            when (page) {
                                0 -> TrackerScreen(viewModel = viewModel)
                                1 -> HistoryScreen(viewModel = viewModel)
                                2 -> SettingsScreen(viewModel = viewModel)
                            }
                        }

                        VerticalPageIndicator(
                            pagerState = pagerState,
                            modifier = Modifier
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun InitializationErrorScreen(error: Throwable) {
        Log.e("PreciousTracker", "Critical error during initialization", error)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            Text(
                text = "Erreur au démarrage.\nVeuillez redémarrer l'application.",
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
