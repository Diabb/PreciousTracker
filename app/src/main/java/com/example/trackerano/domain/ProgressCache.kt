package com.example.trackerano.domain

import com.example.trackerano.data.SessionWithSegments
import java.time.Instant

/**
 * Cache thread-safe pour stocker les résultats de calculs lourds.
 * Permet d'éviter de réinterroger la DB pour les parties statiques des sessions.
 */
object ProgressCache {
    @Volatile
    private var lastSessions: List<SessionWithSegments> = emptyList()
    
    @Volatile
    private var lastCalculatedAt: Instant = Instant.MIN

    fun getSessions(): List<SessionWithSegments> = lastSessions
    fun setSessions(sessions: List<SessionWithSegments>) {
        lastSessions = sessions
        lastCalculatedAt = Instant.now()
    }
    
    fun isValid(maxAgeMillis: Long = 60000): Boolean {
        return lastCalculatedAt.plusMillis(maxAgeMillis).isAfter(Instant.now())
    }
}
