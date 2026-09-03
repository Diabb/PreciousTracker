package com.example.precioustracker.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.precioustracker.data.SpermTestDao
import com.example.precioustracker.data.SpermTestResult
import com.example.precioustracker.domain.time.TimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@HiltViewModel
class MedicalViewModel @Inject constructor(
    private val dao: SpermTestDao,
    private val timeProvider: TimeProvider,
) : ViewModel() {
    val results: StateFlow<List<SpermTestResult>> = dao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val nextTestDate: StateFlow<Instant?> = results
        .map { it.firstOrNull()?.date?.plus(90, ChronoUnit.DAYS) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun addResult(date: Instant, concentration: Double?, mobility: Int?, abstinence: Int?, note: String) {
        viewModelScope.launch {
            dao.insert(SpermTestResult(date = date, concentrationMillionPerMl = concentration, mobilityPercent = mobility, abstinenceDays = abstinence, note = note, createdAt = timeProvider.now()))
        }
    }
}
