package com.diabb.precioustracker.mobile.feature.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.glance.appwidget.updateAll
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.time.Clock
import java.time.Instant

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun companionRepository(): CompanionRepository

    fun clock(): Clock
}

internal fun resolveWidgetEntryPoint(context: Context): WidgetEntryPoint = EntryPointAccessors.fromApplication(
    context.applicationContext,
    WidgetEntryPoint::class.java,
)

internal suspend fun loadWidgetUiState(context: Context): WidgetUiState {
    val entryPoint = resolveWidgetEntryPoint(context)
    val repository = entryPoint.companionRepository()
    repository.ensureSnapshotLoaded()
    val snapshot = repository.snapshotFlow.value
    val clock = entryPoint.clock()
    val now = Instant.now(clock)
    val is24Hour = DateFormat.is24HourFormat(context)
    return buildWidgetUiState(
        snapshot = snapshot,
        now = now,
        zone = clock.zone,
        is24Hour = is24Hour,
    )
}

internal suspend fun updatePreciousWidgets(context: Context) {
    try {
        PreciousMiniWidget().updateAll(context)
        PreciousCompactWidget().updateAll(context)
        PreciousWideWidget().updateAll(context)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Timber.d(error, "Ignoring widget update failure")
    }
}
