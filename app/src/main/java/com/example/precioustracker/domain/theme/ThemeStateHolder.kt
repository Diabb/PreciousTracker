package com.example.precioustracker.domain.theme

import com.example.precioustracker.data.GoalPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton gérant l'état partagé du thème (Sombre/Clair) entre les différents ViewModels.
 */
@Singleton
class ThemeStateHolder @Inject constructor(
    private val goalPreferences: GoalPreferences
) {
    private val _theme = MutableStateFlow(goalPreferences.getTheme())
    val theme: StateFlow<Int> = _theme.asStateFlow()

    fun toggleTheme() {
        val next = if (_theme.value == GoalPreferences.THEME_DARK) {
            GoalPreferences.THEME_LIGHT
        } else {
            GoalPreferences.THEME_DARK
        }
        goalPreferences.setTheme(next)
        _theme.value = next
    }
}
