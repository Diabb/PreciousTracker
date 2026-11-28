package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class AddManualSessionUseCaseTest {

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var refreshScheduling: RefreshSchedulingUseCase
    private lateinit var updateManager: UpdateManager
    private lateinit var timeProvider: FakeTimeProvider
    private lateinit var useCase: AddManualSessionUseCase

    private val now = Instant.parse("2026-09-12T10:00:00Z")

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        refreshScheduling = mockk(relaxed = true)
        updateManager = mockk(relaxed = true)
        timeProvider = FakeTimeProvider(now)
        useCase = AddManualSessionUseCase(repository, refreshScheduling, updateManager, timeProvider)
    }

    @Test
    fun invoke_returnsSuccessAndInsertsWhenValidRangeNoOverlap() = runTest {
        val start = now.minusSeconds(3600)
        val end = now

        val result = useCase(start, end)

        assertEquals(AddManualSessionUseCase.Result.Success, result)
        verify { updateManager.requestAllUpdates() }
        coEvery { refreshScheduling() } just Runs
    }

    @Test
    fun invoke_returnsInvalidRangeWhenEndEqualsStart() = runTest {
        val instant = now

        val result = useCase(instant, instant)

        assertEquals(AddManualSessionUseCase.Result.InvalidRange, result)
    }

    @Test
    fun invoke_returnsFutureEndWhenEndIsInTheFuture() = runTest {
        val start = now.minusSeconds(3600)
        val end = now.plusSeconds(1800)

        val result = useCase(start, end)

        assertEquals(AddManualSessionUseCase.Result.FutureEnd, result)
    }

    @Test
    fun invoke_returnsInvalidRangeWhenEndAfterMidnightAdjustmentEqualsStart() = runTest {
        val start = now
        val end = start.minusSeconds(86400)

        val result = useCase(start, end)

        assertEquals(AddManualSessionUseCase.Result.InvalidRange, result)
    }

    @Test
    fun invoke_adjustsEndToNextDayWhenEndBeforeStart() = runTest {
        // Fin saisie "avant minuit" (ex: debut hier 22h30, fin 21h le meme jour -> 21h le lendemain,
        // toujours dans le passe)
        val start = now.minusSeconds(90000) // now - 25h
        val end = start.minusSeconds(1800)

        val result = useCase(start, end)

        assertEquals(AddManualSessionUseCase.Result.Success, result)
    }

    @Test
    fun invoke_returnsFutureEndWhenAdjustedEndIsInTheFuture() = runTest {
        // Debut now-1h, fin ajustee +18h30 dans le futur : refuse
        val start = now.minusSeconds(3600)
        val end = start.minusSeconds(1800)

        val result = useCase(start, end)

        assertEquals(AddManualSessionUseCase.Result.FutureEnd, result)
    }

    @Test
    fun invoke_returnsOverlapWhenExistingSessionOverlaps() = runTest {
        val existingStart = now.minusSeconds(7200)
        val existingEnd = now.minusSeconds(1800)
        dao.insertSession(
            TrackingSession(
                startedAt = existingStart,
                endedAt = existingEnd,
                status = SessionStatus.COMPLETED,
                createdAt = existingStart,
                updatedAt = existingEnd,
            ),
        )

        val result = useCase(now.minusSeconds(3600), now)

        assertEquals(AddManualSessionUseCase.Result.Overlap, result)
    }

    @Test
    fun invoke_returnsSuccessWhenAdjacentToExistingSession() = runTest {
        val existingStart = now.minusSeconds(7200)
        val boundary = now.minusSeconds(3600)
        dao.insertSession(
            TrackingSession(
                startedAt = existingStart,
                endedAt = boundary,
                status = SessionStatus.COMPLETED,
                createdAt = existingStart,
                updatedAt = boundary,
            ),
        )

        val result = useCase(boundary, now)

        assertEquals(AddManualSessionUseCase.Result.Success, result)
    }
}
