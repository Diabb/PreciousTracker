package com.example.trackerano.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.domain.GetTodayProgressUseCase
import com.example.trackerano.domain.TrackingEngine

class TrackingViewModelFactory(
    private val repository: TrackingRepository,
    private val engine: TrackingEngine,
    private val getTodayProgressUseCase: GetTodayProgressUseCase,
    private val goalPreferences: GoalPreferences
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TrackingViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TrackingViewModel(repository, engine, getTodayProgressUseCase, goalPreferences) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
