package com.diabb.precioustracker

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.diabb.precioustracker.core.designsystem.OneRingRenderer
import com.diabb.precioustracker.core.di.DefaultDispatcher
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.surfaces.notifications.NotificationDispatcher
import com.diabb.precioustracker.surfaces.update.WatchUpdateManager
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class PreciousApp :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationDispatcher: NotificationDispatcher

    @Inject
    lateinit var watchUpdateManager: WatchUpdateManager

    @Inject
    @DefaultDispatcher
    lateinit var defaultDispatcher: CoroutineDispatcher

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val appScope by lazy { CoroutineScope(SupervisorJob() + defaultDispatcher) }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        appScope.launch {
            notificationDispatcher.ensureChannels()
        }
        appScope.launch(ioDispatcher) {
            watchUpdateManager.cleanupTempApk()
            OneRingRenderer.loadTengwarTypeface(this@PreciousApp)
        }
    }
}
