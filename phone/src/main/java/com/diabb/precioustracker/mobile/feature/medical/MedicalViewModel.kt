package com.diabb.precioustracker.mobile.feature.medical

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.di.DefaultDispatcher
import com.diabb.precioustracker.shared.domain.AdvancedAnalytics
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import com.diabb.precioustracker.shared.domain.DomainValidation
import com.diabb.precioustracker.shared.domain.SnapshotAnalytics
import com.diabb.precioustracker.shared.domain.SnapshotConcentrationLevel
import com.diabb.precioustracker.shared.domain.SpermTestCompliance
import com.diabb.precioustracker.shared.protocol.CommandStatus
import com.diabb.precioustracker.shared.protocol.CompanionSnapshot
import com.diabb.precioustracker.shared.protocol.SnapshotSpermTest
import com.diabb.precioustracker.shared.protocol.WatchCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

@Immutable
data class SpermTestItem(val test: SnapshotSpermTest, val level: SnapshotConcentrationLevel?, val compliance90d: SpermTestCompliance? = null)

@Immutable
data class MedicalUiState(
    val tests: ImmutableList<SpermTestItem> = persistentListOf(),
    val daysUntilNextTest: Long? = null,
    val nextTestDateEpochMs: Long? = null,
    val hasOverride: Boolean = false,
    val phase: ContraceptionPhase = ContraceptionPhase.INITIATION,
    val isConnected: Boolean = false,
    val isCompanionMode: Boolean = false,
    val isBusy: Boolean = false,
    val isLoaded: Boolean = true,
)

@HiltViewModel
class MedicalViewModel @Inject constructor(
    private val repository: CompanionRepository,
    private val clock: Clock,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val busyFlow = MutableStateFlow(false)
    private val refreshTicks = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val feedbackChannel = Channel<CommandStatus>(Channel.BUFFERED)
    val feedbackEvents: Flow<CommandStatus> = feedbackChannel.receiveAsFlow()

    val uiState: StateFlow<MedicalUiState> = combine(
        combine(repository.snapshotFlow, repository.isLoadedFlow, ::Pair),
        repository.connectionStateFlow,
        repository.isCompanionModeFlow,
        busyFlow,
        refreshTicks.onStart { emit(Unit) },
    ) { (snapshot, isLoaded), connection, isCompanionMode, busy, _ ->
        buildState(snapshot, isLoaded, connection, isCompanionMode, busy)
    }
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = MedicalUiState(isLoaded = repository.isLoadedFlow.value),
        )

    fun refresh() {
        refreshTicks.tryEmit(Unit)
    }

    fun testById(id: Long): SnapshotSpermTest? = uiState.value.tests.firstOrNull { it.test.id == id }?.test

    fun addSpermTest(dateEpochMs: Long, concentration: Double?, mobility: Int?, abstinenceDays: Int?, note: String, onSaved: () -> Unit = {}) {
        if (!DomainValidation.isValidSpermTest(dateEpochMs, concentration, mobility, abstinenceDays)) {
            viewModelScope.launch { feedbackChannel.send(CommandStatus.INVALID_RANGE) }
        } else {
            sendMutation(
                WatchCommand.AddSpermTest(
                    dateEpochMs = dateEpochMs,
                    concentrationMillionPerMl = concentration,
                    mobilityPercent = mobility,
                    abstinenceDays = abstinenceDays,
                    note = DomainValidation.sanitizeNote(note),
                ),
                onSaved = onSaved,
            )
        }
    }

    fun updateSpermTest(id: Long, dateEpochMs: Long, concentration: Double?, mobility: Int?, abstinenceDays: Int?, note: String, onSaved: () -> Unit = {}) {
        if (!DomainValidation.isValidSpermTest(dateEpochMs, concentration, mobility, abstinenceDays)) {
            viewModelScope.launch { feedbackChannel.send(CommandStatus.INVALID_RANGE) }
        } else {
            sendMutation(
                WatchCommand.UpdateSpermTest(
                    id = id,
                    dateEpochMs = dateEpochMs,
                    concentrationMillionPerMl = concentration,
                    mobilityPercent = mobility,
                    abstinenceDays = abstinenceDays,
                    note = DomainValidation.sanitizeNote(note),
                ),
                onSaved = onSaved,
            )
        }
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

    private fun buildState(
        snapshot: CompanionSnapshot?,
        isLoaded: Boolean,
        connection: WatchConnectionState,
        isCompanionMode: Boolean,
        busy: Boolean,
    ): MedicalUiState {
        val isConnected = connection.isWritable
        if (snapshot == null) {
            return MedicalUiState(isConnected = isConnected, isCompanionMode = isCompanionMode, isBusy = busy, isLoaded = isLoaded)
        }
        val now = Instant.now(clock)
        val zone = clock.zone
        val nextTest = SnapshotAnalytics.computeNextTestDate(snapshot.spermTests, snapshot.settings.nextTestOverrideEpochMs)
        val daysUntil = SnapshotAnalytics.daysUntil(nextTest, now, zone)
        val summaries = SnapshotAnalytics.computeDailySummaries(snapshot, now, zone)
        val complianceByTest = AdvancedAnalytics.computeSpermTestCompliance(summaries, snapshot.spermTests, zone)
        val items = snapshot.spermTests
            .sortedByDescending { it.dateEpochMs }
            .map { test ->
                SpermTestItem(
                    test = test,
                    level = SnapshotAnalytics.classifyConcentration(test.concentrationMillionPerMl),
                    compliance90d = complianceByTest[test.id],
                )
            }
            .toImmutableList()
        return MedicalUiState(
            tests = items,
            daysUntilNextTest = daysUntil,
            nextTestDateEpochMs = nextTest?.toEpochMilli(),
            hasOverride = snapshot.settings.nextTestOverrideEpochMs != null,
            phase = SnapshotAnalytics.computeContraceptionPhase(snapshot.spermTests),
            isConnected = isConnected,
            isCompanionMode = isCompanionMode,
            isBusy = busy,
            isLoaded = isLoaded,
        )
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L
    }
}
