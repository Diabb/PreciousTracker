package com.diabb.precioustracker.feature

object TrackerTestTags {
    const val CLOCK_TEXT = "tracker_clock_text"
    const val SUBTITLE_TEXT = "tracker_subtitle_text"
    const val PRIMARY_BUTTON = "tracker_primary_button"
    const val FINISH_BUTTON = "tracker_finish_button"
    const val GOAL_FORGED_OVERLAY = "tracker_goal_forged_overlay"
}

object HistoryTestTags {
    const val ADD_BUTTON = "history_add_button"
    const val REMOVE_TIME_BUTTON = "history_remove_time_button"
    const val EMPTY_TEXT = "history_empty_text"
    const val STREAK_ROW = "history_streak_row"
    const val OLDER_MONTHS_BUTTON = "history_older_months_button"

    fun monthRow(yearMonth: String): String = "history_month_$yearMonth"
}

object DialTestTags {
    const val DELTA_TEXT = "dial_delta_text"
    const val STATUS_TEXT = "dial_status_text"
    const val PRECISION_BUTTON = "dial_precision_button"
    const val START_CHIP = "dial_start_chip"
    const val END_CHIP = "dial_end_chip"
    const val DECREASE_BUTTON = "dial_decrease_button"
    const val INCREASE_BUTTON = "dial_increase_button"
    const val CONFIRM_BUTTON = "dial_confirm_button"
}

object MoreTestTags {
    const val MEDICAL_BUTTON = "hub_medical_button"
    const val SETTINGS_BUTTON = "hub_settings_button"
}

object SettingsTestTags {
    const val GOAL_VALUE = "settings_goal_value"
    const val BACKUP_JSON = "settings_backup_json"
    const val CLEAR_ALL = "settings_clear_all"
}
