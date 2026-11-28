package com.diabb.precioustracker.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SpermTestDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: SpermTestDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.spermTestDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun getAll_empty_returnsEmptyList() = runTest {
        dao.getAll().test {
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun insert_thenGetAll_returnsInsertedResult() = runTest {
        val now = Instant.parse("2026-08-25T08:00:00Z")
        val result = SpermTestResult(
            date = now,
            concentrationMillionPerMl = 5.5,
            mobilityPercent = 40,
            note = "test",
            createdAt = now,
        )
        dao.insert(result)

        dao.getAll().test {
            val items = awaitItem()
            assertEquals(1, items.size)
            assertEquals(5.5, items[0].concentrationMillionPerMl!!, 0.001)
            assertEquals(40, items[0].mobilityPercent)
            assertEquals("test", items[0].note)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun getAll_returnsResultsSortedByDateDescending() = runTest {
        val date1 = Instant.parse("2026-08-25T08:00:00Z")
        val date2 = Instant.parse("2026-08-20T08:00:00Z")
        val date3 = Instant.parse("2026-08-28T08:00:00Z")
        dao.insert(SpermTestResult(date = date2, concentrationMillionPerMl = 1.0, mobilityPercent = 10, createdAt = date2))
        dao.insert(SpermTestResult(date = date3, concentrationMillionPerMl = 2.0, mobilityPercent = 20, createdAt = date3))
        dao.insert(SpermTestResult(date = date1, concentrationMillionPerMl = 3.0, mobilityPercent = 30, createdAt = date1))

        dao.getAll().test {
            val items = awaitItem()
            assertEquals(3, items.size)
            assertEquals(date3, items[0].date)
            assertEquals(date1, items[1].date)
            assertEquals(date2, items[2].date)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun delete_removesResultById() = runTest {
        val now = Instant.parse("2026-08-25T08:00:00Z")
        val id = dao.insert(SpermTestResult(date = now, concentrationMillionPerMl = 5.0, mobilityPercent = 40, createdAt = now))

        dao.delete(id)

        dao.getAll().test {
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun insert_multipleResults_allRetrieved() = runTest {
        val base = Instant.parse("2026-08-25T08:00:00Z")
        for (i in 1..5) {
            dao.insert(
                SpermTestResult(
                    date = base.plusSeconds(i.toLong() * 86400),
                    concentrationMillionPerMl = i.toDouble(),
                    mobilityPercent = i * 10,
                    createdAt = base,
                ),
            )
        }

        dao.getAll().test {
            assertEquals(5, awaitItem().size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun insert_nullConcentrationAndMobility_persistedAndRetrieved() = runTest {
        val now = Instant.parse("2026-08-25T08:00:00Z")
        dao.insert(SpermTestResult(date = now, concentrationMillionPerMl = null, mobilityPercent = null, createdAt = now))

        dao.getAll().test {
            val item = awaitItem()[0]
            assertEquals(null, item.concentrationMillionPerMl)
            assertEquals(null, item.mobilityPercent)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun deleteAll_removesAllResults() = runTest {
        val base = Instant.parse("2026-08-25T08:00:00Z")
        dao.insert(SpermTestResult(date = base, concentrationMillionPerMl = 1.0, mobilityPercent = 10, createdAt = base))
        dao.insert(SpermTestResult(date = base.plusSeconds(86400), concentrationMillionPerMl = 0.5, mobilityPercent = 5, createdAt = base))

        dao.deleteAll()

        dao.getAll().test {
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
