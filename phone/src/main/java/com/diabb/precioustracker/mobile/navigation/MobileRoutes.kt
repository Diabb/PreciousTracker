package com.diabb.precioustracker.mobile.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface MobileRoute : NavKey

@Serializable
data object TrackerTabKey : MobileRoute

@Serializable
data object HistoryTabKey : MobileRoute

@Serializable
data object MedicalTabKey : MobileRoute

@Serializable
data object SettingsTabKey : MobileRoute

@Serializable
data class DayDetailKey(val epochDay: Long) : MobileRoute

@Serializable
data class AddSessionKey(val epochDay: Long? = null) : MobileRoute

@Serializable
data class RemoveWearTimeKey(val epochDay: Long) : MobileRoute

@Serializable
data class AddSpermTestKey(val editTestId: Long? = null) : MobileRoute
