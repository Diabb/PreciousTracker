package com.diabb.precioustracker.domain.usecase

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.SessionWithSegments
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.data.TrackingSession
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import com.diabb.precioustracker.export.CsvExporter
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ExportDataUseCaseTest {

    private val repository = mockk<TrackingRepository>(relaxed = true)
    private val spermTestDao = mockk<SpermTestDao>(relaxed = true)
    private val csvExporter = mockk<CsvExporter>(relaxed = true)
    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val timeProvider = FakeTimeProvider(Instant.parse("2026-08-25T12:00:00Z"))
    private lateinit var useCase: ExportDataUseCase
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        coEvery { goalPreferences.getGoalHours() } returns 15
        useCase = ExportDataUseCase(repository, spermTestDao, csvExporter, goalPreferences, timeProvider)
    }

    @Test
    fun invoke_returnsNullWhenNoSessionsAndNoSpermTests() = runTest {
        every { repository.getAllSessionsWithSegments() } returns flowOf(emptyList())
        every { spermTestDao.getAll() } returns flowOf(emptyList())

        val result = useCase(context)

        assertNull(result)
    }

    @Test
    fun invoke_returnsFileWhenSessionsExist() = runTest {
        val session = SessionWithSegments(
            session = TrackingSession(
                startedAt = Instant.parse("2026-08-25T08:00:00Z"),
                endedAt = Instant.parse("2026-08-25T10:00:00Z"),
                status = SessionStatus.COMPLETED,
            ),
            segments = emptyList(),
        )
        every { repository.getAllSessionsWithSegments() } returns flowOf(listOf(session))
        every { spermTestDao.getAll() } returns flowOf(emptyList())
        val expectedFile = File(context.cacheDir, "export.csv")
        coEvery { csvExporter.writeToExternal(any(), any(), any(), any(), any(), any()) } returns expectedFile

        val result = useCase(context)

        assertNotNull(result)
        assertEquals(expectedFile, result)
    }

    @Test
    fun invoke_returnsFileWhenSpermTestsExistWithoutSessions() = runTest {
        val test = SpermTestResult(
            id = 1,
            date = Instant.parse("2026-08-20T00:00:00Z"),
            concentrationMillionPerMl = 25.0,
            mobilityPercent = 60,
            note = "",
            createdAt = Instant.parse("2026-08-20T08:00:00Z"),
        )
        every { repository.getAllSessionsWithSegments() } returns flowOf(emptyList())
        every { spermTestDao.getAll() } returns flowOf(listOf(test))
        val expectedFile = File(context.cacheDir, "export.csv")
        coEvery { csvExporter.writeToExternal(any(), any(), any(), any(), any(), any()) } returns expectedFile

        val result = useCase(context)

        assertNotNull(result)
        assertEquals(expectedFile, result)
    }
}
