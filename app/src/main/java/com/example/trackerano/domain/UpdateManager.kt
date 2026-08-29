package com.example.trackerano.domain

import android.content.ComponentName
import android.content.Context
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.tiles.TileService
import com.example.trackerano.complication.MainComplicationService
import com.example.trackerano.tile.TrackingTileService

class UpdateManager(private val context: Context) {
    fun requestAllUpdates() {
        requestComplicationUpdate()
        requestTileUpdate()
    }

    fun requestComplicationUpdate() {
        ComplicationDataSourceUpdateRequester
            .create(context, ComponentName(context, MainComplicationService::class.java))
            .requestUpdateAll()
    }

    fun requestTileUpdate() {
        TileService.getUpdater(context)
            .requestUpdate(TrackingTileService::class.java)
    }
}
