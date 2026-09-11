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
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

private const val SUBSCRIPTION_TIMEOUT_MS = 5000L
private const val DAYS_BETWEEN_SPERM_TESTS = 90L

@HiltViewModel
class MedicalViewModel @Inject constructor(
    private val dao: SpermTestDao,
    private val goalPreferences: GoalPreferences,
    private val timeProvider: TimeProvider,
) : ViewModel() {

    val results: StateFlow<List<SpermTestResult>> = dao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyList())

    val nextTestDate: StateFlow<Instant?> = results
        .map { list ->
            goalPreferences.getNextTestDateOverride()
                ?: list.firstOrNull()?.date?.plus(DAYS_BETWEEN_SPERM_TESTS, ChronoUnit.DAYS)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    val daysUntilNextTest: StateFlow<Long?> = nextTestDate
        .map { date -> date?.let { ChronoUnit.DAYS.between(timeProvider.now(), it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    suspend fun addResult(testDate: LocalDate, concentration: Double?, mobility: Int?) {
        val dateInstant = testDate.atStartOfDay(ZoneId.systemDefault()).toInstant()
        dao.insert(
            SpermTestResult(
                date = dateInstant,
                concentrationMillionPerMl = concentration,
                mobilityPercent = mobility,
                note = "",
                createdAt = timeProvider.now(),
            ),
        )
    }

    fun deleteResult(id: Long) {
        viewModelScope.launch {
            dao.delete(id)
        }
    }

    fun setNextTestDate(date: Instant) {
        viewModelScope.launch {
            goalPreferences.setNextTestDateOverride(date)
        }
    }

    fun resetNextTestDateToAuto() {
        viewModelScope.launch {
            goalPreferences.setNextTestDateOverride(null)
        }
    }

    fun getFallbackDate(): Instant = timeProvider.now()
}
