package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.UpdateManager
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant

class DeleteSessionUseCaseTest {

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private lateinit var refreshScheduling: RefreshSchedulingUseCase
    private lateinit var updateManager: UpdateManager
    private lateinit var useCase: DeleteSessionUseCase

    private val now = Instant.parse("2026-09-12T10:00:00Z")

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        refreshScheduling = mockk(relaxed = true)
        updateManager = mockk(relaxed = true)
        useCase = DeleteSessionUseCase(repository, refreshScheduling, updateManager)
    }

    @Test
    fun invoke_deletesSessionAndRequestsUpdates() = runTest {
        val sessionId = dao.insertSession(
            TrackingSession(
                startedAt = now,
                createdAt = now,
                updatedAt = now,
            ),
        )

        useCase(sessionId)

        assertNull(dao.getSessionById(sessionId))
        verify { updateManager.requestAllUpdates() }
    }
}
