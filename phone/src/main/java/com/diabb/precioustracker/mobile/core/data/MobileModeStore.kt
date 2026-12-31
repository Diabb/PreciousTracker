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

enum class MobileThemeMode {
    SYSTEM,
    OBSIDIAN,
    ALABASTER,
    ;

    companion object {
        internal const val LEGACY_OLED_NAME = "OLED"

        fun fromStorage(raw: String?): MobileThemeMode = when (raw) {
            LEGACY_OLED_NAME -> OBSIDIAN
            else -> entries.firstOrNull { it.name == raw } ?: SYSTEM
        }
    }
}

@Singleton
class MobileModeStore private constructor(
    private val prefs: SharedPreferences?,
    initialCompanionMode: Boolean,
    initialLaunchPermissionsRequested: Boolean = false,
    initialThemeMode: MobileThemeMode = MobileThemeMode.SYSTEM,
    initialOledBlackEnabled: Boolean = false,
    initialGeekStatsEnabled: Boolean = false,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    private constructor(prefs: SharedPreferences) : this(
        prefs = prefs,
        initialCompanionMode = prefs.getBoolean(KEY_COMPANION_MODE, false),
        initialLaunchPermissionsRequested = prefs.getBoolean(KEY_LAUNCH_PERMISSIONS_REQUESTED, false),
        initialThemeMode = MobileThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null)),
        initialOledBlackEnabled = prefs.getBoolean(
            KEY_OLED_BLACK_ENABLED,
            prefs.getString(KEY_THEME_MODE, null) == MobileThemeMode.LEGACY_OLED_NAME,
        ),
        initialGeekStatsEnabled = prefs.getBoolean(KEY_GEEK_STATS_ENABLED, false),
    )

    private val _isCompanionMode = MutableStateFlow(initialCompanionMode)
    val isCompanionMode: StateFlow<Boolean> = _isCompanionMode.asStateFlow()

    private val _themeMode = MutableStateFlow(initialThemeMode)
    val themeMode: StateFlow<MobileThemeMode> = _themeMode.asStateFlow()

    private val _oledBlackEnabled = MutableStateFlow(initialOledBlackEnabled)
    val oledBlackEnabled: StateFlow<Boolean> = _oledBlackEnabled.asStateFlow()

    private val _geekStatsEnabled = MutableStateFlow(initialGeekStatsEnabled)
    val geekStatsEnabled: StateFlow<Boolean> = _geekStatsEnabled.asStateFlow()

    @Volatile
    private var launchPermissionsRequested: Boolean = initialLaunchPermissionsRequested

    fun setCompanionMode(enabled: Boolean) {
        prefs?.edit { putBoolean(KEY_COMPANION_MODE, enabled) }
        _isCompanionMode.value = enabled
    }

    fun setThemeMode(mode: MobileThemeMode) {
        prefs?.edit { putString(KEY_THEME_MODE, mode.name) }
        _themeMode.value = mode
    }

    fun setOledBlackEnabled(enabled: Boolean) {
        prefs?.edit { putBoolean(KEY_OLED_BLACK_ENABLED, enabled) }
        _oledBlackEnabled.value = enabled
    }

    fun setGeekStatsEnabled(enabled: Boolean) {
        prefs?.edit { putBoolean(KEY_GEEK_STATS_ENABLED, enabled) }
        _geekStatsEnabled.value = enabled
    }

    fun hasRequestedLaunchPermissions(): Boolean = prefs?.getBoolean(KEY_LAUNCH_PERMISSIONS_REQUESTED, launchPermissionsRequested) ?: launchPermissionsRequested

    fun markLaunchPermissionsRequested() {
        launchPermissionsRequested = true
        prefs?.edit { putBoolean(KEY_LAUNCH_PERMISSIONS_REQUESTED, true) }
    }

    companion object {
        private const val PREFS_NAME = "precious_mobile_mode"
        private const val KEY_COMPANION_MODE = "companion_mode_sticky"
        private const val KEY_LAUNCH_PERMISSIONS_REQUESTED = "launch_permissions_requested"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_OLED_BLACK_ENABLED = "oled_black_enabled"
        private const val KEY_GEEK_STATS_ENABLED = "geek_stats_enabled"

        fun forTesting(
            initialCompanionMode: Boolean,
            initialLaunchPermissionsRequested: Boolean = false,
            initialThemeMode: MobileThemeMode = MobileThemeMode.SYSTEM,
            initialOledBlackEnabled: Boolean = false,
            initialGeekStatsEnabled: Boolean = false,
        ): MobileModeStore = MobileModeStore(
            prefs = null,
            initialCompanionMode = initialCompanionMode,
            initialLaunchPermissionsRequested = initialLaunchPermissionsRequested,
            initialThemeMode = initialThemeMode,
            initialOledBlackEnabled = initialOledBlackEnabled,
            initialGeekStatsEnabled = initialGeekStatsEnabled,
        )
    }
}
