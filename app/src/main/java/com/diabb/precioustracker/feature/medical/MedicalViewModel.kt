package com.diabb.precioustracker.feature.medical

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.core.di.DefaultDispatcher
import com.diabb.precioustracker.core.domain.SpermTest
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

@Immutable
data class MedicalUiState(
    val tests: ImmutableList<SpermTest> = persistentListOf(),
    val nextTestDate: Instant? = null,
    val daysUntilNextTest: Long? = null,
    val hasManualOverride: Boolean = false,
    val phase: ContraceptionPhase = ContraceptionPhase.INITIATION,
    val today: LocalDate = LocalDate.now(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

sealed interface MedicalAction {
    data class AddTest(val date: LocalDate, val concentrationMillionPerMl: Double?, val mobilityPercent: Int?, val abstinenceDays: Int? = null) : MedicalAction

    data class UpdateTest(
        val id: Long,
        val date: LocalDate,
        val concentrationMillionPerMl: Double?,
        val mobilityPercent: Int?,
        val abstinenceDays: Int? = null,
    ) : MedicalAction

    data class DeleteTest(val id: Long) : MedicalAction
    data class ShiftNextTestDays(val deltaDays: Long) : MedicalAction
    data object ResetNextTestAuto : MedicalAction
    data object Refresh : MedicalAction
}

sealed interface MedicalEvent {
    data object Saved : MedicalEvent
}

@HiltViewModel
class MedicalViewModel @Inject constructor(
    private val controller: TrackingController,
    private val timeSource: TimeSource,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val _events = Channel<MedicalEvent>(Channel.BUFFERED)
    val events: Flow<MedicalEvent> = _events.receiveAsFlow()

    private val refreshTicks = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    val uiState: StateFlow<MedicalUiState> = combine(
        controller.spermTestsFlow,
        controller.settingsFlow,
        refreshTicks.onStart { emit(Unit) },
    ) { tests, settings, _ ->
        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val nextDate = WearEngine.computeNextTestDate(tests, settings.nextTestOverride)
        MedicalUiState(
            tests = tests.toImmutableList(),
            nextTestDate = nextDate,
            daysUntilNextTest = WearEngine.daysUntil(nextDate, now, zone),
            hasManualOverride = settings.nextTestOverride != null,
            phase = WearEngine.computeContraceptionPhase(tests),
            today = now.atZone(zone).toLocalDate(),
            zoneId = zone,
        )
    }.flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = MedicalUiState(
                today = timeSource.now().atZone(timeSource.zoneId()).toLocalDate(),
                zoneId = timeSource.zoneId(),
            ),
        )

    fun currentDate(): LocalDate = timeSource.now().atZone(timeSource.zoneId()).toLocalDate()

    fun onAction(action: MedicalAction) {
        when (action) {
            MedicalAction.Refresh -> {
                refreshTicks.tryEmit(Unit)
            }
            is MedicalAction.AddTest -> viewModelScope.launch {
                val instant = action.date
                    .atTime(LocalTime.NOON)
                    .atZone(timeSource.zoneId())
                    .toInstant()
                withContext(NonCancellable) {
                    controller.addSpermTest(
                        date = instant,
                        concentrationMillionPerMl = action.concentrationMillionPerMl,
                        mobilityPercent = action.mobilityPercent,
                        abstinenceDays = action.abstinenceDays,
                    )
                    controller.setNextTestOverride(null)
                }
                _events.send(MedicalEvent.Saved)
            }
            is MedicalAction.UpdateTest -> viewModelScope.launch {
                val instant = action.date
                    .atTime(LocalTime.NOON)
                    .atZone(timeSource.zoneId())
                    .toInstant()
                val existingNote = uiState.value.tests.firstOrNull { it.id == action.id }?.note.orEmpty()
                withContext(NonCancellable) {
                    controller.updateSpermTest(
                        id = action.id,
                        date = instant,
                        concentrationMillionPerMl = action.concentrationMillionPerMl,
                        mobilityPercent = action.mobilityPercent,
                        abstinenceDays = action.abstinenceDays,
                        note = existingNote,
                    )
                }
                _events.send(MedicalEvent.Saved)
            }
            is MedicalAction.DeleteTest -> viewModelScope.launch {
                controller.deleteSpermTest(action.id)
            }
            is MedicalAction.ShiftNextTestDays -> viewModelScope.launch {
                val base = uiState.value.nextTestDate ?: timeSource.now()
                controller.setNextTestOverride(base.plus(action.deltaDays, ChronoUnit.DAYS))
            }
            MedicalAction.ResetNextTestAuto -> viewModelScope.launch {
                controller.setNextTestOverride(null)
            }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
