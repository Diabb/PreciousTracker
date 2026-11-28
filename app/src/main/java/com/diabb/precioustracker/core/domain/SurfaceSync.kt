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
class WearSurfaceSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SurfaceSync {
    override fun requestRefresh() {
        runCatching {
            TileService.getUpdater(context).requestUpdate(PreciousTileService::class.java)
        }.onFailure { Timber.w(it, "Tile refresh request failed") }

        runCatching {
            ComplicationDataSourceUpdateRequester.create(
                context = context,
                complicationDataSourceComponent = ComponentName(context, PreciousComplicationService::class.java),
            ).requestUpdateAll()
        }.onFailure { Timber.w(it, "Complication refresh request failed") }
    }
}
