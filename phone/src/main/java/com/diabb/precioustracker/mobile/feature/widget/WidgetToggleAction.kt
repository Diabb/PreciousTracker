package com.diabb.precioustracker.mobile.feature.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import com.diabb.precioustracker.shared.protocol.WatchCommand

class WidgetToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val entryPoint = resolveWidgetEntryPoint(context)
        val repository = entryPoint.companionRepository()
        val state = loadWidgetUiState(context)
        val command = when (state.status) {
            SnapshotWearStatus.IDLE -> WatchCommand.Start
            SnapshotWearStatus.WEARING -> WatchCommand.Pause
            SnapshotWearStatus.PAUSED -> WatchCommand.Resume
        }
        repository.sendCommand(command)
        updatePreciousWidgets(context)
    }
}
