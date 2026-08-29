package com.example.trackerano.domain

import com.example.trackerano.data.SessionWithSegments
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/**
 * Cache réactif pour stocker les sessions du jour en mémoire vive.
 * Sert de "Source de Vérité" intermédiaire entre la base de données Room et les composants UI.
 * 
 * Évite les requêtes DB redondantes et coûteuses en énergie, particulièrement lors de la mise à jour 
 * simultanée du ViewModel, des Tiles et des Complications.
 */
object ProgressCache {
    private val _sessionsState = MutableStateFlow<List<SessionWithSegments>>(emptyList())
    
    /**
     * Flux d'état (StateFlow) permettant d'observer les changements des sessions du jour.
     */
    val sessionsState: StateFlow<List<SessionWithSegments>> = _sessionsState.asStateFlow()
    
    @Volatile
    private var lastCalculatedAt: Instant = Instant.MIN

    /**
     * Retourne la valeur actuelle brute stockée dans le cache (accès synchrone).
     */
    fun getSessions(): List<SessionWithSegments> = _sessionsState.value

    /**
     * Met à jour le cache avec une nouvelle liste de sessions et notifie tous les observateurs.
     * Enregistre également le timestamp de mise à jour pour la gestion de la validité.
     */
    fun setSessions(sessions: List<SessionWithSegments>) {
        _sessionsState.value = sessions
        lastCalculatedAt = Instant.now()
    }
    
    /**
     * Vérifie si les données en cache sont encore considérées comme fraîches.
     * 
     * @param maxAgeMillis L'âge maximum autorisé en millisecondes (défaut: 60s).
     * @return True si le cache est récent et initialisé.
     */
    fun isValid(maxAgeMillis: Long = 60000): Boolean {
        if (lastCalculatedAt == Instant.MIN) return false
        return lastCalculatedAt.plusMillis(maxAgeMillis).isAfter(Instant.now())
    }

    /**
     * Réinitialise complètement le cache. 
     * À appeler lors d'une suppression de données ou d'une déconnexion.
     */
    fun invalidate() {
        lastCalculatedAt = Instant.MIN
        _sessionsState.value = emptyList()
    }
}
