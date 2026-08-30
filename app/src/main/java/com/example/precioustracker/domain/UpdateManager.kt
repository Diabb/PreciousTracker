package com.example.precioustracker.domain

import android.content.ComponentName
import android.content.Context
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.tiles.TileService
import com.example.precioustracker.complication.MainComplicationService
import com.example.precioustracker.tile.TrackingTileService

/**
 * Centralise les requêtes de mise à jour des composants système Wear OS (Tuiles et Complications).
 */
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
