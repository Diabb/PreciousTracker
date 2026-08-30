package com.example.precioustracker.tile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.usecase.StopTrackingUseCase
import com.example.precioustracker.domain.usecase.ToggleTrackingUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class TrackingReceiver : BroadcastReceiver() {
    @Inject lateinit var toggleTrackingUseCase: ToggleTrackingUseCase
    @Inject lateinit var stopTrackingUseCase: StopTrackingUseCase
    @Inject lateinit var repository: TrackingRepository

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val activeSession = repository.getActiveSession()
                when (action) {
                    ACTION_TOGGLE -> {
                        toggleTrackingUseCase()
                    }
                    ACTION_STOP -> {
                        if (activeSession != null) {
                            stopTrackingUseCase(activeSession.id)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.example.precioustracker.action.TOGGLE"
        const val ACTION_STOP = "com.example.precioustracker.action.STOP"
    }
}
