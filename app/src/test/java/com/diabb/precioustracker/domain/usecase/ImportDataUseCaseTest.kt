package com.diabb.precioustracker.domain.usecase

import com.diabb.precioustracker.data.FakeTrackingDao
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.GoalCalculator
import com.diabb.precioustracker.domain.TrackingCalculator
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.FakeTimeProvider
import com.diabb.precioustracker.export.CsvImporter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ImportDataUseCaseTest {

    private lateinit var dao: FakeTrackingDao
    private lateinit var repository: TrackingRepository
    private val spermTestsFlow = MutableStateFlow<List<SpermTestResult>>(emptyList())
    private val spermTestDao = mockk<SpermTestDao>(relaxed = true)
    private val goalPreferences = mockk<GoalPreferences>(relaxed = true)
    private val refreshSchedulingUseCase = mockk<RefreshSchedulingUseCase>(relaxed = true)
    private val updateManager = mockk<UpdateManager>(relaxed = true)
    private val calculator = TrackingCalculator()
    private val zone = ZoneOffset.UTC
    private val now = Instant.parse("2026-11-28T14:00:00Z")
    private val timeProvider = FakeTimeProvider(now, zone)

    private lateinit var useCase: ImportDataUseCase

    @Before
    fun setUp() {
        dao = FakeTrackingDao()
        repository = TrackingRepository(dao)
        coEvery { spermTestDao.getAll() } returns spermTestsFlow
        coEvery { spermTestDao.insert(any()) } answers {
            val item = firstArg<SpermTestResult>()
            val nextId = (spermTestsFlow.value.size + 1).toLong()
            spermTestsFlow.value = spermTestsFlow.value + item.copy(id = nextId)
            nextId
        }
        useCase = ImportDataUseCase(
            repository = repository,
            spermTestDao = spermTestDao,
            csvImporter = CsvImporter(),
            goalPreferences = goalPreferences,
            calculator = calculator,
            refreshSchedulingUseCase = refreshSchedulingUseCase,
            updateManager = updateManager,
            timeProvider = timeProvider,
        )
    }

    @Test
    fun importsPastAndTodayEntriesWithoutDuplicates() = runTest {
        val csv = """
            metadata,report_type,daily_summaries
            metadata,export_date,2026-11-28
            metadata,daily_goal_hours,15

            date,total_duration_formatted,total_seconds,goal_reached_percent,is_goal_reached
            2026-11-28,04h02,14534,26%,false
            2026-11-27,15h19,55194,100%,true
            2026-11-26,00h00,0,0%,false

            metadata,section,sperm_tests

            test_date,concentration_million_per_ml,mobility_percent,note,created_at
            2026-11-10,0.5,10,ras,2026-11-10T12:00:00Z
        """.trimIndent()

        val firstResult = useCase(csv)
        assertEquals(ImportResult.Success(daysImported = 2, spermTestsImported = 1, goalHoursUpdated = 15), firstResult)

        val sessions = repository.getAllSessionsWithSegments().first()
        assertEquals(2, sessions.size)

        val todaySession = sessions.first { it.session.startedAt.atZone(zone).toLocalDate() == LocalDate.of(2026, 11, 28) }
        val pastSession = sessions.first { it.session.startedAt.atZone(zone).toLocalDate() == LocalDate.of(2026, 11, 27) }
        assertTrue(todaySession.session.isManual)
        assertEquals(now, todaySession.session.endedAt)
        assertFalse(pastSession.session.isManual)

        val summaries = calculator.calculateDailySummaries(
            sessions = sessions,
            goalCalculator = GoalCalculator(15),
            zoneId = zone,
            now = now,
            requestedStartDate = LocalDate.of(2026, 11, 27),
        )
        val byDate = summaries.associateBy { it.date }
        assertEquals(14534_000L, byDate[LocalDate.of(2026, 11, 28)]?.totalMillis)
        assertEquals(55194_000L, byDate[LocalDate.of(2026, 11, 27)]?.totalMillis)

        coVerify { goalPreferences.setGoalHours(15) }
        coVerify { refreshSchedulingUseCase() }
        verify { updateManager.requestAllUpdates() }

        // Ré-importation idempotente : aucun doublon créé
        val secondResult = useCase(csv)
        assertEquals(ImportResult.Success(daysImported = 0, spermTestsImported = 0, goalHoursUpdated = 15), secondResult)
        assertEquals(2, repository.getAllSessionsWithSegments().first().size)
        assertEquals(1, spermTestsFlow.value.size)
    }

    @Test
    fun returnsInvalidOrEmptyForEmptyCsv() = runTest {
        val result = useCase("metadata,report_type,daily_summaries\n")
        assertEquals(ImportResult.InvalidOrEmpty, result)
    }
}
