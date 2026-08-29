package com.example.trackerano.di

import android.content.Context
import com.example.trackerano.data.AppDatabase
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.TrackingDao
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.domain.GetTodayProgressUseCase
import com.example.trackerano.domain.TrackingEngine
import com.example.trackerano.domain.UpdateManager
import com.example.trackerano.notifications.GoalScheduler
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
    fun provideTrackingEngine(
        repository: TrackingRepository,
        scheduler: GoalScheduler,
        updateManager: UpdateManager,
        getTodayProgressUseCase: GetTodayProgressUseCase
    ): TrackingEngine {
        return TrackingEngine(repository, scheduler, updateManager, getTodayProgressUseCase)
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
