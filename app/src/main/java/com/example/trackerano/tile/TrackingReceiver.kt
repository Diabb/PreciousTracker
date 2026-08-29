package com.example.trackerano.tile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.trackerano.data.SessionStatus
import com.example.trackerano.data.TrackingRepository
import com.example.trackerano.domain.TrackingEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class TrackingReceiver : BroadcastReceiver() {
    @Inject
    lateinit var engine: TrackingEngine
    @Inject
    lateinit var repository: TrackingRepository

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val activeSession = repository.getActiveSession()
                when (action) {
                    ACTION_TOGGLE -> {
                        if (activeSession == null) {
                            engine.start()
                        } else if (activeSession.status == SessionStatus.TRACKING) {
                            engine.pause(activeSession.id)
                        } else if (activeSession.status == SessionStatus.PAUSED) {
                            engine.resume(activeSession.id)
                        }
                    }
                    ACTION_STOP -> {
                        if (activeSession != null) {
                            engine.stop(activeSession.id)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.example.trackerano.action.TOGGLE"
        const val ACTION_STOP = "com.example.trackerano.action.STOP"
    }
}
