package com.diabb.precioustracker.domain.theme

import com.diabb.precioustracker.data.GoalPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton gérant l'état partagé du thème entre les différents ViewModels.
 */
@Singleton
class ThemeStateHolder @Inject constructor(
    goalPreferences: GoalPreferences,
) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    val theme: StateFlow<Int> = goalPreferences.themeFlow
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = GoalPreferences.THEME_DARK,
        )
}
