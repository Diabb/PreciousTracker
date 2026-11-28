package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.notifications.GoalScheduler
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class ClearAllDataUseCaseTest {

    private lateinit var repository: TrackingRepository
    private lateinit var spermTestDao: SpermTestDao
    private lateinit var goalPreferences: GoalPreferences
    private lateinit var scheduler: GoalScheduler
    private lateinit var updateManager: UpdateManager
    private lateinit var useCase: ClearAllDataUseCase

    @Before
    fun setUp() {
        repository = TrackingRepository(FakeTrackingDao())
        spermTestDao = mockk(relaxed = true)
        goalPreferences = mockk(relaxed = true)
        scheduler = mockk(relaxed = true)
        updateManager = mockk(relaxed = true)
        useCase = ClearAllDataUseCase(repository, spermTestDao, goalPreferences, scheduler, updateManager)
    }

    @Test
    fun invoke_cancelsAllScheduledWorkClearsDataAndRequestsUpdates() = runTest {
        useCase()

        verify { scheduler.cancelAll() }
        coVerify { spermTestDao.deleteAll() }
        coVerify { goalPreferences.clearTrackingState() }
        verify { updateManager.requestAllUpdates() }
    }
}
