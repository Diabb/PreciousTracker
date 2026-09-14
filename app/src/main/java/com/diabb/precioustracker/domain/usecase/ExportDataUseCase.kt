package com.diabb.precioustracker.domain.usecase

import android.content.Context
import com.diabb.precioustracker.data.GoalPreferences
import com.diabb.precioustracker.data.SpermTestDao
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.time.TimeProvider
import com.diabb.precioustracker.export.CsvExporter
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject

/**
 * Use Case gérant l'exportation des données de suivi au format CSV.
 */
class ExportDataUseCase @Inject constructor(
    private val repository: TrackingRepository,
    private val spermTestDao: SpermTestDao,
    private val csvExporter: CsvExporter,
    private val goalPreferences: GoalPreferences,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(context: Context): File? {
        val sessions = repository.getAllSessionsWithSegments().first()
        val spermTests = spermTestDao.getAll().first()
        if (sessions.isEmpty() && spermTests.isEmpty()) return null
        return csvExporter.writeToExternal(
            context, sessions, goalPreferences.getGoalHours(), timeProvider.now(), spermTests, timeProvider.zoneId(),
        )
    }
}
