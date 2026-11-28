package com.diabb.precioustracker.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.domain.time.TimeProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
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

    val nextTestDate: StateFlow<Instant?> = combine(
        results,
        goalPreferences.nextTestDateOverrideFlow,
    ) { list, override ->
        override ?: list.firstOrNull()?.date?.plus(DAYS_BETWEEN_SPERM_TESTS, ChronoUnit.DAYS)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    val daysUntilNextTest: StateFlow<Long?> = nextTestDate
        .map { date ->
            date?.let {
                val zone = timeProvider.zoneId()
                val today = timeProvider.now().atZone(zone).toLocalDate()
                val target = it.atZone(zone).toLocalDate()
                ChronoUnit.DAYS.between(today, target)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    suspend fun addResult(testDate: LocalDate, concentration: Double?, mobility: Int?) {
        val dateInstant = testDate.atStartOfDay(timeProvider.zoneId()).toInstant()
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
