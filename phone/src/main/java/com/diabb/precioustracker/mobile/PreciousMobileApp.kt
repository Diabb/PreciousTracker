package com.diabb.precioustracker.mobile

import android.app.Application
import com.diabb.precioustracker.mobile.core.datalayer.CompanionRepository
import com.diabb.precioustracker.mobile.core.designsystem.TengwarFontCache
import com.diabb.precioustracker.mobile.core.di.IoDispatcher
import com.diabb.precioustracker.mobile.core.update.WatchApkInspector
import com.diabb.precioustracker.mobile.feature.widget.updatePreciousWidgets
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class PreciousMobileApp : Application() {
    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    @Inject
    lateinit var companionRepository: CompanionRepository

    @Inject
    lateinit var apkInspector: WatchApkInspector

    private val appScope by lazy { CoroutineScope(SupervisorJob() + ioDispatcher) }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        appScope.launch {
            apkInspector.clearStaged()
        }
        appScope.launch {
            TengwarFontCache.load(this@PreciousMobileApp)
        }
        appScope.launch {
            companionRepository.snapshotFlow
                .drop(1)
                .collect {
                    updatePreciousWidgets(this@PreciousMobileApp)
                }
        }
    }
}
