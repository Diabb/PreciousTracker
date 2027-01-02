package com.diabb.precioustracker.mobile.core.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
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

@Immutable
data class PersistentNotifConfig(
    val enabled: Boolean = false,
    val showWhenIdle: Boolean = false,
    val showGoalInfo: Boolean = true,
    val showProgressPercent: Boolean = true,
    val showEstimatedEnd: Boolean = true,
    val showPauseResumeAction: Boolean = true,
    val showFinishAction: Boolean = true,
    val showStartActionWhenIdle: Boolean = true,
    val showOnLockscreen: Boolean = false,
)

@Singleton
class MobileModeStore private constructor(
    private val prefs: SharedPreferences?,
    initialCompanionMode: Boolean,
    initialThemeMode: MobileThemeMode = MobileThemeMode.SYSTEM,
    initialOledBlackEnabled: Boolean = false,
    initialGeekStatsEnabled: Boolean = false,
    initialPersistentNotifConfig: PersistentNotifConfig = PersistentNotifConfig(),
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    private constructor(prefs: SharedPreferences) : this(
        prefs = prefs,
        initialCompanionMode = prefs.getBoolean(KEY_COMPANION_MODE, false),
        initialThemeMode = MobileThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null)),
        initialOledBlackEnabled = prefs.getBoolean(
            KEY_OLED_BLACK_ENABLED,
            prefs.getString(KEY_THEME_MODE, null) == MobileThemeMode.LEGACY_OLED_NAME,
        ),
        initialGeekStatsEnabled = prefs.getBoolean(KEY_GEEK_STATS_ENABLED, false),
        initialPersistentNotifConfig = PersistentNotifConfig(
            enabled = prefs.getBoolean(KEY_PERSISTENT_NOTIF_ENABLED, false),
            showWhenIdle = prefs.getBoolean(KEY_PERSISTENT_NOTIF_SHOW_WHEN_IDLE, false),
            showGoalInfo = prefs.getBoolean(KEY_PERSISTENT_NOTIF_SHOW_GOAL, true),
            showProgressPercent = prefs.getBoolean(KEY_PERSISTENT_NOTIF_SHOW_PROGRESS, true),
            showEstimatedEnd = prefs.getBoolean(KEY_PERSISTENT_NOTIF_SHOW_ESTIMATED_END, true),
            showPauseResumeAction = prefs.getBoolean(KEY_PERSISTENT_NOTIF_ACTION_PAUSE_RESUME, true),
            showFinishAction = prefs.getBoolean(KEY_PERSISTENT_NOTIF_ACTION_FINISH, true),
            showStartActionWhenIdle = prefs.getBoolean(KEY_PERSISTENT_NOTIF_ACTION_START_IDLE, true),
            showOnLockscreen = prefs.getBoolean(KEY_PERSISTENT_NOTIF_SHOW_LOCKSCREEN, false),
        ),
    )

    private val _isCompanionMode = MutableStateFlow(initialCompanionMode)
    val isCompanionMode: StateFlow<Boolean> = _isCompanionMode.asStateFlow()

    private val _themeMode = MutableStateFlow(initialThemeMode)
    val themeMode: StateFlow<MobileThemeMode> = _themeMode.asStateFlow()

    private val _oledBlackEnabled = MutableStateFlow(initialOledBlackEnabled)
    val oledBlackEnabled: StateFlow<Boolean> = _oledBlackEnabled.asStateFlow()

    private val _geekStatsEnabled = MutableStateFlow(initialGeekStatsEnabled)
    val geekStatsEnabled: StateFlow<Boolean> = _geekStatsEnabled.asStateFlow()

    private val _persistentNotifConfig = MutableStateFlow(initialPersistentNotifConfig)
    val persistentNotifConfig: StateFlow<PersistentNotifConfig> = _persistentNotifConfig.asStateFlow()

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

    fun setPersistentNotifConfig(config: PersistentNotifConfig) {
        prefs?.edit {
            putBoolean(KEY_PERSISTENT_NOTIF_ENABLED, config.enabled)
            putBoolean(KEY_PERSISTENT_NOTIF_SHOW_WHEN_IDLE, config.showWhenIdle)
            putBoolean(KEY_PERSISTENT_NOTIF_SHOW_GOAL, config.showGoalInfo)
            putBoolean(KEY_PERSISTENT_NOTIF_SHOW_PROGRESS, config.showProgressPercent)
            putBoolean(KEY_PERSISTENT_NOTIF_SHOW_ESTIMATED_END, config.showEstimatedEnd)
            putBoolean(KEY_PERSISTENT_NOTIF_ACTION_PAUSE_RESUME, config.showPauseResumeAction)
            putBoolean(KEY_PERSISTENT_NOTIF_ACTION_FINISH, config.showFinishAction)
            putBoolean(KEY_PERSISTENT_NOTIF_ACTION_START_IDLE, config.showStartActionWhenIdle)
            putBoolean(KEY_PERSISTENT_NOTIF_SHOW_LOCKSCREEN, config.showOnLockscreen)
        }
        _persistentNotifConfig.value = config
    }

    companion object {
        private const val PREFS_NAME = "precious_mobile_mode"
        private const val KEY_COMPANION_MODE = "companion_mode_sticky"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_OLED_BLACK_ENABLED = "oled_black_enabled"
        private const val KEY_GEEK_STATS_ENABLED = "geek_stats_enabled"
        private const val KEY_PERSISTENT_NOTIF_ENABLED = "persistent_notif_enabled"
        private const val KEY_PERSISTENT_NOTIF_SHOW_WHEN_IDLE = "persistent_notif_show_when_idle"
        private const val KEY_PERSISTENT_NOTIF_SHOW_GOAL = "persistent_notif_show_goal"
        private const val KEY_PERSISTENT_NOTIF_SHOW_PROGRESS = "persistent_notif_show_progress"
        private const val KEY_PERSISTENT_NOTIF_SHOW_ESTIMATED_END = "persistent_notif_show_estimated_end"
        private const val KEY_PERSISTENT_NOTIF_ACTION_PAUSE_RESUME = "persistent_notif_action_pause_resume"
        private const val KEY_PERSISTENT_NOTIF_ACTION_FINISH = "persistent_notif_action_finish"
        private const val KEY_PERSISTENT_NOTIF_ACTION_START_IDLE = "persistent_notif_action_start_idle"
        private const val KEY_PERSISTENT_NOTIF_SHOW_LOCKSCREEN = "persistent_notif_show_lockscreen"

        fun forTesting(
            initialCompanionMode: Boolean,
            initialThemeMode: MobileThemeMode = MobileThemeMode.SYSTEM,
            initialOledBlackEnabled: Boolean = false,
            initialGeekStatsEnabled: Boolean = false,
            initialPersistentNotifConfig: PersistentNotifConfig = PersistentNotifConfig(),
        ): MobileModeStore = MobileModeStore(
            prefs = null,
            initialCompanionMode = initialCompanionMode,
            initialThemeMode = initialThemeMode,
            initialOledBlackEnabled = initialOledBlackEnabled,
            initialGeekStatsEnabled = initialGeekStatsEnabled,
            initialPersistentNotifConfig = initialPersistentNotifConfig,
        )
    }
}
