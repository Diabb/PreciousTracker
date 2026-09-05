package com.example.precioustracker.domain.theme

import com.example.precioustracker.data.GoalPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton gérant l'état partagé du thème (Sombre/Clair) entre les différents ViewModels.
 */
@Singleton
class ThemeStateHolder @Inject constructor(
    private val goalPreferences: GoalPreferences
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    val theme: StateFlow<Int> = goalPreferences.themeFlow
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = GoalPreferences.THEME_DARK
        )

    suspend fun toggleTheme() {
        val next = if (theme.value == GoalPreferences.THEME_DARK) {
            GoalPreferences.THEME_LIGHT
        } else {
            GoalPreferences.THEME_DARK
        }
        goalPreferences.setTheme(next)
    }
}
