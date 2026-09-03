package com.example.precioustracker.di

import android.content.Context
import com.example.precioustracker.data.AppDatabase
import com.example.precioustracker.data.GoalPreferences
import com.example.precioustracker.data.SpermTestDao
import com.example.precioustracker.data.TrackingDao
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.UpdateManager
import com.example.precioustracker.domain.time.SystemTimeProvider
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.notifications.GoalScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Module Dagger Hilt pour la fourniture des dépendances de la couche Data et Domain.
 * Définit comment injecter la base de données, les repositories, et les moteurs de calcul.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getDatabase(context)
    }

    @Provides
    fun provideTrackingDao(database: AppDatabase): TrackingDao {
        return database.trackingDao()
    }

    @Provides
    fun provideSpermTestDao(database: AppDatabase): SpermTestDao {
        return database.spermTestDao()
    }

    @Provides
    @Singleton
    fun provideTrackingRepository(dao: TrackingDao): TrackingRepository {
        return TrackingRepository(dao)
    }

    @Provides
    @Singleton
    fun provideGoalPreferences(@ApplicationContext context: Context): GoalPreferences {
        return GoalPreferences(context)
    }

    @Provides
    @Singleton
    fun provideUpdateManager(@ApplicationContext context: Context): UpdateManager {
        return UpdateManager(context)
    }

    @Provides
    @Singleton
    fun provideGoalScheduler(@ApplicationContext context: Context): GoalScheduler {
        return GoalScheduler(context)
    }

    @Provides
    @Singleton
    fun provideTimeProvider(impl: SystemTimeProvider): TimeProvider {
        return impl
    }

    @Provides
    @Singleton
    fun provideGetTodayProgressUseCase(
        repository: TrackingRepository,
        goalPreferences: GoalPreferences
    ): GetTodayProgressUseCase {
        return GetTodayProgressUseCase(repository, goalPreferences)
    }
}
