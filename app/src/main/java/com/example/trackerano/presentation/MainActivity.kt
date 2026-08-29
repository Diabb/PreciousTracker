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
import com.example.trackerano.data.AppDatabase
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.domain.GetTodayProgressUseCase
import com.example.trackerano.domain.TrackingEngine
import com.example.trackerano.domain.UpdateManager
import com.example.trackerano.notifications.GoalHelper
import com.example.trackerano.notifications.GoalScheduler
import com.example.trackerano.presentation.theme.TrackerANOTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        GoalHelper(this).createNotificationChannel()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        
        val viewModelFactoryResult = runCatching {
            val database = AppDatabase.getDatabase(this)
            val repository = TrackingRepository(database.trackingDao())
            val scheduler = GoalScheduler(this)
            val updateManager = UpdateManager(this)
            val engine = TrackingEngine(repository, scheduler, updateManager)
            val goalPreferences = GoalPreferences(this)
            val getTodayProgressUseCase = GetTodayProgressUseCase(repository, goalPreferences)
            TrackingViewModelFactory(repository, engine, getTodayProgressUseCase, goalPreferences)
        }

        setContent {
            TrackerANOTheme {
                viewModelFactoryResult.onSuccess { factory ->
                    MainContent(factory)
                }.onFailure { error ->
                    InitializationErrorScreen(error)
                }
            }
        }
    }

    @Composable
    private fun MainContent(factory: TrackingViewModelFactory) {
        val viewModel: TrackingViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
            factory = factory
        )
        
        val pagerState = rememberPagerState(pageCount = { 3 }) // 0: Tracker, 1: History, 2: Settings
        val swipeState = rememberSwipeToDismissBoxState()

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
                        userScrollEnabled = true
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

    @Composable
    private fun InitializationErrorScreen(error: Throwable) {
        Log.e("TrackerANO", "Critical error during initialization", error)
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
