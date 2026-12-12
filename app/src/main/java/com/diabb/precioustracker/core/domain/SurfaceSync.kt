package com.diabb.precioustracker.core.domain

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.diabb.precioustracker.surfaces.complication.PreciousComplicationService
import com.diabb.precioustracker.surfaces.tile.PreciousTileService
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

interface SurfaceSync {
    fun requestRefresh()
}

@Singleton
class WearSurfaceSync @Inject constructor(@param:ApplicationContext private val context: Context) : SurfaceSync {
    private val complicationComponent by lazy {
        ComponentName(context, PreciousComplicationService::class.java)
    }
    private val complicationRequester by lazy {
        ComplicationDataSourceUpdateRequester.create(
            context = context,
            complicationDataSourceComponent = complicationComponent,
        )
    }

    override fun requestRefresh() {
        runCatching {
            TileService.getUpdater(context).requestUpdate(PreciousTileService::class.java)
        }.onFailure { Timber.w(it, "Tile refresh request failed") }

        runCatching {
            complicationRequester.requestUpdateAll()
        }.onFailure { Timber.w(it, "Complication refresh request failed") }
    }
}
