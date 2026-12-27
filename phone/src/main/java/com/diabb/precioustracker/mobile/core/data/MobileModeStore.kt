package com.diabb.precioustracker.mobile.core.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MobileModeStore private constructor(private val prefs: SharedPreferences?, initialCompanionMode: Boolean) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        initialCompanionMode = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_COMPANION_MODE, false),
    )

    private val _isCompanionMode = MutableStateFlow(initialCompanionMode)
    val isCompanionMode: StateFlow<Boolean> = _isCompanionMode.asStateFlow()

    fun setCompanionMode(enabled: Boolean) {
        prefs?.edit { putBoolean(KEY_COMPANION_MODE, enabled) }
        _isCompanionMode.value = enabled
    }

    companion object {
        private const val PREFS_NAME = "precious_mobile_mode"
        private const val KEY_COMPANION_MODE = "companion_mode_sticky"

        fun forTesting(initialCompanionMode: Boolean): MobileModeStore = MobileModeStore(
            prefs = null,
            initialCompanionMode = initialCompanionMode,
        )
    }
}
