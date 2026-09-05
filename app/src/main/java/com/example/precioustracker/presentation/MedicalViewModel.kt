package com.example.precioustracker.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.precioustracker.data.GoalPreferences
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
    private val goalPreferences: GoalPreferences,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    val results: StateFlow<List<SpermTestResult>> = dao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val nextTestDate: StateFlow<Instant?> = results
        .map { list ->
            goalPreferences.getNextTestDateOverride()
                ?: list.firstOrNull()?.date?.plus(90, ChronoUnit.DAYS)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val daysUntilNextTest: StateFlow<Long?> = nextTestDate
        .map { date -> date?.let { ChronoUnit.DAYS.between(timeProvider.now(), it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    suspend fun addResult(daysAgo: Int, concentration: Double?, mobility: Int?) {
        val testDate = timeProvider.now().minus(daysAgo.toLong(), ChronoUnit.DAYS)
        dao.insert(
            SpermTestResult(
                date = testDate,
                concentrationMillionPerMl = concentration,
                mobilityPercent = mobility,
                note = "",
                createdAt = timeProvider.now()
            )
        )
    }

    fun deleteResult(id: Long) {
        viewModelScope.launch {
            dao.delete(id)
        }
    }

    fun setNextTestDate(date: Instant) = goalPreferences.setNextTestDateOverride(date)

    fun resetNextTestDateToAuto() = goalPreferences.setNextTestDateOverride(null)

    fun getFallbackDate(): Instant = timeProvider.now()
}
