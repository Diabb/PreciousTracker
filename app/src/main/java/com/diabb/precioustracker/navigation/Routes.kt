package com.diabb.precioustracker.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute : NavKey

@Serializable
data class DayDetailNavKey(val dateIso: String) : NavKey

@Serializable
data class RemoveWearTimeNavKey(val dateIso: String) : NavKey

@Serializable
data object AddSessionNavKey : NavKey

@Serializable
data object MedicalNavKey : NavKey

@Serializable
data class AddSpermTestNavKey(val editTestId: Long? = null) : NavKey

@Serializable
data object SettingsNavKey : NavKey
