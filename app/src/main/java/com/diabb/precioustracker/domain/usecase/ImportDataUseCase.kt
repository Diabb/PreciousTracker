package com.diabb.precioustracker.domain.usecase

import android.content.Context
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SessionWithSegments
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.SpermTestResult
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.TrackingCalculator
import com.diabb.precioustracker.domain.UpdateManager
import com.diabb.precioustracker.domain.time.TimeProvider
import com.diabb.precioustracker.export.CsvImporter
import com.diabb.precioustracker.export.ImportedDailyEntry
import com.diabb.precioustracker.export.ImportedSpermTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Résultat d'une opération d'importation CSV.
 */
sealed interface ImportResult {
    data object NoFileFound : ImportResult
    data object InvalidOrEmpty : ImportResult
    data class Success(
        val daysImported: Int,
        val spermTestsImported: Int,
        val goalHoursUpdated: Int?,
    ) : ImportResult
}

/**
 * Use Case gérant l'importation d'un rapport CSV exporté précédemment.
 *
 * Comportement :
 * - Recherche le fichier `.csv` le plus récent dans le dossier `exports/` de l'app.
 * - Fusionne sans doublon : les jours ayant déjà du temps suivi et les spermogrammes identiques sont ignorés.
 * - Les jours passés sont insérés comme sessions terminées (`isManual = false`) pour isoler les cycles [com.diabb.precioustracker.domain.WearDay].
 * - La journée en cours est insérée comme session manuelle (`isManual = true`) se terminant à `now`
 *   afin qu'un redémarrage immédiat du suivi cumule le temps de la journée.
 */
class ImportDataUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val spermTestDao: SpermTestDao,
    private val csvImporter: CsvImporter,
    private val goalPreferences: GoalPreferences,
    private val calculator: TrackingCalculator,
    private val refreshSchedulingUseCase: RefreshSchedulingUseCase,
    private val updateManager: UpdateManager,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(context: Context): ImportResult {
        val file = withContext(Dispatchers.IO) { csvImporter.findLatestCsvFile(context) }
            ?: return ImportResult.NoFileFound

        val content = try {
            withContext(Dispatchers.IO) { file.readText(Charsets.UTF_8) }
        } catch (e: IOException) {
            Timber.e(e, "Impossible de lire le fichier CSV : %s", file.absolutePath)
            return ImportResult.InvalidOrEmpty
        }

        Timber.i("Import CSV depuis : %s", file.absolutePath)
        return invoke(content)
    }

    suspend operator fun invoke(csvContent: String): ImportResult {
        val parsed = csvImporter.parse(csvContent)
        if (parsed.dailyEntries.isEmpty() && parsed.spermTests.isEmpty()) {
            return ImportResult.InvalidOrEmpty
        }

        val now = timeProvider.now()
        val zoneId = timeProvider.zoneId()
        val today = now.atZone(zoneId).toLocalDate()

        val goalUpdated = parsed.goalHours?.let { hours ->
            goalPreferences.setGoalHours(hours)
            hours
        }

        val existingSessions = repository.getAllSessionsWithSegments().first()
        val daysImported = importDailyEntries(
            entries = parsed.dailyEntries,
            existingSessions = existingSessions,
            today = today,
            now = now,
            zoneId = zoneId,
        )

        val existingTests = spermTestDao.getAll().first()
        val testsImported = importSpermTests(
            tests = parsed.spermTests,
            existingTests = existingTests,
            now = now,
            zoneId = zoneId,
        )

        if (daysImported > 0 || testsImported > 0 || goalUpdated != null) {
            refreshSchedulingUseCase()
            updateManager.requestAllUpdates()
        }

        return ImportResult.Success(
            daysImported = daysImported,
            spermTestsImported = testsImported,
            goalHoursUpdated = goalUpdated,
        )
    }

    private suspend fun importDailyEntries(
        entries: List<ImportedDailyEntry>,
        existingSessions: List<SessionWithSegments>,
        today: LocalDate,
        now: Instant,
        zoneId: ZoneId,
    ): Int {
        var imported = 0
        for (entry in entries.filterNot { it.date.isAfter(today) }.sortedBy { it.date }) {
            val startOfDay = entry.date.atStartOfDay(zoneId).toInstant()
            val endOfDay = entry.date.plusDays(1).atStartOfDay(zoneId).toInstant()
            val existingMillis = calculator.calculateDurationInWindow(existingSessions, startOfDay, endOfDay, now)

            if (existingMillis == 0L) {
                val maxDaySeconds = ChronoUnit.SECONDS.between(startOfDay, endOfDay)
                val clampedSeconds = entry.totalSeconds.coerceAtMost(maxDaySeconds)
                val isToday = entry.date == today
                val (start, end) = computeInterval(
                    startOfDay = startOfDay,
                    endOfDay = endOfDay,
                    now = now,
                    clampedSeconds = clampedSeconds,
                    isToday = isToday,
                )

                if (start.isBefore(end)) {
                    repository.insertImportedSession(
                        start = start,
                        end = end,
                        now = now,
                        isManual = isToday,
                    )
                    imported++
                }
            }
        }
        return imported
    }

    private fun computeInterval(
        startOfDay: Instant,
        endOfDay: Instant,
        now: Instant,
        clampedSeconds: Long,
        isToday: Boolean,
    ): Pair<Instant, Instant> {
        return if (isToday) {
            val end = if (now.isBefore(endOfDay)) now else endOfDay
            val candidateStart = end.minusSeconds(clampedSeconds)
            val start = if (candidateStart.isBefore(startOfDay)) startOfDay else candidateStart
            start to end
        } else {
            startOfDay to startOfDay.plusSeconds(clampedSeconds)
        }
    }

    private suspend fun importSpermTests(
        tests: List<ImportedSpermTest>,
        existingTests: List<SpermTestResult>,
        now: Instant,
        zoneId: ZoneId,
    ): Int {
        val existingKeys = existingTests.map { existing ->
            SpermTestKey(
                date = existing.date.atZone(zoneId).toLocalDate(),
                concentration = existing.concentrationMillionPerMl,
                mobility = existing.mobilityPercent,
                note = existing.note,
            )
        }.toMutableSet()

        var imported = 0
        for (test in tests.sortedBy { it.date }) {
            val key = SpermTestKey(
                date = test.date,
                concentration = test.concentrationMillionPerMl,
                mobility = test.mobilityPercent,
                note = test.note,
            )
            if (existingKeys.add(key)) {
                spermTestDao.insert(
                    SpermTestResult(
                        date = test.date.atStartOfDay(zoneId).toInstant(),
                        concentrationMillionPerMl = test.concentrationMillionPerMl,
                        mobilityPercent = test.mobilityPercent,
                        note = test.note,
                        createdAt = test.createdAt ?: now,
                    ),
                )
                imported++
            }
        }
        return imported
    }

    private data class SpermTestKey(
        val date: LocalDate,
        val concentration: Double?,
        val mobility: Int?,
        val note: String,
    )
}
