package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import com.diabb.precioustracker.shared.protocol.WatchCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

@Immutable
data class SpermTestItem(val test: SnapshotSpermTest, val level: SnapshotConcentrationLevel?)

@Immutable
data class MedicalUiState(
    val tests: ImmutableList<SpermTestItem> = persistentListOf(),
    val daysUntilNextTest: Long? = null,
    val nextTestDateEpochMs: Long? = null,
    val hasOverride: Boolean = false,
    val phase: ContraceptionPhase = ContraceptionPhase.INITIATION,
    val isConnected: Boolean = false,
    val isBusy: Boolean = false,
)

@HiltViewModel
class MedicalViewModel @Inject constructor(private val repository: CompanionRepository, private val clock: Clock) : ViewModel() {
    private val busyFlow = MutableStateFlow(false)
    private val feedbackChannel = Channel<CommandStatus>(Channel.BUFFERED)
    val feedbackEvents: Flow<CommandStatus> = feedbackChannel.receiveAsFlow()

    val uiState: StateFlow<MedicalUiState> = combine(
        repository.snapshotFlow,
        repository.connectionStateFlow,
        busyFlow,
    ) { snapshot, connection, busy ->
        buildState(snapshot, connection, busy)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = MedicalUiState(),
    )

    fun testById(id: Long): SnapshotSpermTest? = uiState.value.tests.firstOrNull { it.test.id == id }?.test

    fun addSpermTest(dateEpochMs: Long, concentration: Double?, mobility: Int?, abstinenceDays: Int?, note: String, onSaved: () -> Unit = {}) {
        if (!areInputsValid(dateEpochMs, concentration, mobility, abstinenceDays)) {
            viewModelScope.launch { feedbackChannel.send(CommandStatus.INVALID_RANGE) }
        } else {
            val cleanNote = note.trim().take(DomainConstants.MAX_NOTE_LENGTH)
            sendMutation(
                WatchCommand.AddSpermTest(
                    dateEpochMs = dateEpochMs,
                    concentrationMillionPerMl = concentration,
                    mobilityPercent = mobility,
                    abstinenceDays = abstinenceDays,
                    note = cleanNote,
                ),
                onSaved = onSaved,
            )
        }
    }

    fun updateSpermTest(id: Long, dateEpochMs: Long, concentration: Double?, mobility: Int?, abstinenceDays: Int?, note: String, onSaved: () -> Unit = {}) {
        if (!areInputsValid(dateEpochMs, concentration, mobility, abstinenceDays)) {
            viewModelScope.launch { feedbackChannel.send(CommandStatus.INVALID_RANGE) }
        } else {
            val cleanNote = note.trim().take(DomainConstants.MAX_NOTE_LENGTH)
            sendMutation(
                WatchCommand.UpdateSpermTest(
                    id = id,
                    dateEpochMs = dateEpochMs,
                    concentrationMillionPerMl = concentration,
                    mobilityPercent = mobility,
                    abstinenceDays = abstinenceDays,
                    note = cleanNote,
                ),
                onSaved = onSaved,
            )
        }
    }

    private fun areInputsValid(dateEpochMs: Long, concentration: Double?, mobility: Int?, abstinenceDays: Int?): Boolean {
        val concOk = concentration == null ||
            (concentration.isFinite() && concentration in 0.0..DomainConstants.MAX_CONCENTRATION_MILLION_PER_ML)
        val mobOk = mobility == null || mobility in 0..DomainConstants.MAX_MOBILITY_PERCENT
        val abstOk = abstinenceDays == null ||
            abstinenceDays in DomainConstants.MIN_ABSTINENCE_DAYS..DomainConstants.MAX_ABSTINENCE_DAYS
        return dateEpochMs > 0L && concOk && mobOk && abstOk && (concentration != null || mobility != null)
    }

    fun deleteSpermTest(id: Long) {
        sendMutation(WatchCommand.DeleteSpermTest(id))
    }

    fun setNextTestOverride(epochMs: Long?) {
        sendMutation(WatchCommand.SetNextTestOverride(epochMs))
    }

    private fun sendMutation(command: WatchCommand, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            busyFlow.value = true
            try {
                val response = repository.sendCommand(command)
                feedbackChannel.send(response.status)
                if (response.status == CommandStatus.OK) {
                    onSaved()
                }
            } finally {
                busyFlow.value = false
            }
        }
    }

    private fun buildState(snapshot: CompanionSnapshot?, connection: WatchConnectionState, busy: Boolean): MedicalUiState {
        val isConnected = connection.isWritable
        if (snapshot == null) {
            return MedicalUiState(isConnected = isConnected, isBusy = busy)
        }
        val now = Instant.now(clock)
        val zone = clock.zone
        val nextTest = SnapshotAnalytics.computeNextTestDate(snapshot.spermTests, snapshot.settings.nextTestOverrideEpochMs)
        val daysUntil = SnapshotAnalytics.daysUntil(nextTest, now, zone)
        val items = snapshot.spermTests
            .sortedByDescending { it.dateEpochMs }
            .map { test -> SpermTestItem(test, SnapshotAnalytics.classifyConcentration(test.concentrationMillionPerMl)) }
            .toImmutableList()
        return MedicalUiState(
            tests = items,
            daysUntilNextTest = daysUntil,
            nextTestDateEpochMs = nextTest?.toEpochMilli(),
            hasOverride = snapshot.settings.nextTestOverrideEpochMs != null,
            phase = SnapshotAnalytics.computeContraceptionPhase(snapshot.spermTests),
            isConnected = isConnected,
            isBusy = busy,
        )
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
