package com.diabb.precioustracker.core.di

import android.content.Context
import androidx.work.WorkManager
import com.diabb.precioustracker.core.data.PreciousDatabase
import com.diabb.precioustracker.core.data.SpermTestDao
import com.diabb.precioustracker.core.data.WearSessionDao
import com.diabb.precioustracker.core.domain.CompanionSync
import com.diabb.precioustracker.core.domain.ReminderCoordinator
import com.diabb.precioustracker.core.domain.SurfaceSync
import com.diabb.precioustracker.core.domain.SystemTimeSource
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.WearSurfaceSync
import com.diabb.precioustracker.surfaces.companion.WearCompanionSync
import com.diabb.precioustracker.surfaces.notifications.WorkReminderCoordinator
import com.diabb.precioustracker.surfaces.update.AndroidWatchAppInfoProvider
import com.diabb.precioustracker.surfaces.update.WatchAppInfoProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object DatabaseProvidersModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PreciousDatabase = PreciousDatabase.create(context)

    @Provides
    fun provideSessionDao(db: PreciousDatabase): WearSessionDao = db.sessionDao()

    @Provides
    fun provideSpermTestDao(db: PreciousDatabase): SpermTestDao = db.spermTestDao()

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)

    @Provides
    @DefaultDispatcher
    @Suppress("InjectDispatcher")
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @IoDispatcher
    @Suppress("InjectDispatcher")
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreBindingsModule {
    @Binds
    @Singleton
    abstract fun bindTimeSource(impl: SystemTimeSource): TimeSource

    @Binds
    @Singleton
    abstract fun bindSurfaceSync(impl: WearSurfaceSync): SurfaceSync

    @Binds
    @Singleton
    abstract fun bindReminderCoordinator(impl: WorkReminderCoordinator): ReminderCoordinator

    @Binds
    @Singleton
    abstract fun bindCompanionSync(impl: WearCompanionSync): CompanionSync

    @Binds
    @Singleton
    abstract fun bindWatchAppInfoProvider(impl: AndroidWatchAppInfoProvider): WatchAppInfoProvider
}
