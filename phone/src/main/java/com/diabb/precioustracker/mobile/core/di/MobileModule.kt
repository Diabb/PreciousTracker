package com.diabb.precioustracker.mobile.core.di

import com.diabb.precioustracker.mobile.core.datalayer.DataLayerWatchBridge
import com.diabb.precioustracker.mobile.core.datalayer.WatchBridge
import com.diabb.precioustracker.mobile.core.reminders.MobileReminderScheduler
import com.diabb.precioustracker.mobile.core.reminders.ReminderScheduler
import com.diabb.precioustracker.mobile.core.update.AndroidApkInspector
import com.diabb.precioustracker.mobile.core.update.GitHubReleaseClient
import com.diabb.precioustracker.mobile.core.update.ReleaseUpdateClient
import com.diabb.precioustracker.mobile.core.update.WatchApkInspector
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Module
@InstallIn(SingletonComponent::class)
object MobileProvidersModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    @IoDispatcher
    @Suppress("InjectDispatcher")
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    @Suppress("InjectDispatcher")
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
}

@Module
@InstallIn(SingletonComponent::class)
abstract class MobileBindingsModule {
    @Binds
    @Singleton
    abstract fun bindWatchBridge(impl: DataLayerWatchBridge): WatchBridge

    @Binds
    @Singleton
    abstract fun bindReminderScheduler(impl: MobileReminderScheduler): ReminderScheduler

    @Binds
    @Singleton
    abstract fun bindWatchApkInspector(impl: AndroidApkInspector): WatchApkInspector

    @Binds
    @Singleton
    abstract fun bindReleaseUpdateClient(impl: GitHubReleaseClient): ReleaseUpdateClient
}
