package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.notifications.GoalScheduler
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class ClearAllDataUseCaseTest {

    private lateinit var repository: TrackingRepository
    private lateinit var scheduler: GoalScheduler
    private lateinit var updateManager: UpdateManager
    private lateinit var useCase: ClearAllDataUseCase

    @Before
    fun setUp() {
        repository = TrackingRepository(FakeTrackingDao())
        scheduler = mockk(relaxed = true)
        updateManager = mockk(relaxed = true)
        useCase = ClearAllDataUseCase(repository, scheduler, updateManager)
    }

    @Test
    fun invoke_cancelsAllScheduledWorkClearsDataAndRequestsUpdates() = runTest {
        useCase()

        verify { scheduler.cancelAll() }
        verify { updateManager.requestAllUpdates() }
    }
}
