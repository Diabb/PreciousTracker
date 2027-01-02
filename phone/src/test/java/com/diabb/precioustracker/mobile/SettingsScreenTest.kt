package com.diabb.precioustracker.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.data.PersistentNotifConfig
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.mobile.feature.settings.SettingsScreen
import com.diabb.precioustracker.mobile.feature.settings.SettingsUiState
import com.diabb.precioustracker.mobile.feature.settings.WatchUpdateUiState
import com.diabb.precioustracker.shared.domain.StagedApkInfo
import com.diabb.precioustracker.shared.protocol.SnapshotSettings
import com.diabb.precioustracker.shared.protocol.WatchAppInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `settings display preferences allow toggling oled black and switching to alabaster theme`() {
        var selectedTheme: MobileThemeMode? = null
        var oledEnabled: Boolean? = null
        composeRule.setContent {
            PreciousMobileTheme(themeMode = MobileThemeMode.OBSIDIAN) {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.AutonomousLocal,
                        themeMode = MobileThemeMode.OBSIDIAN,
                        oledBlackEnabled = false,
                        geekStatsEnabled = false,
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                    onSelectThemeMode = { selectedTheme = it },
                    onToggleOledBlack = { oledEnabled = it },
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Display"))
        composeRule.onNodeWithText("Display").assertIsDisplayed()
        composeRule.onNodeWithText("Pure black (OLED)").assertIsDisplayed().performClick()
        assertEquals(true, oledEnabled)
        composeRule.onNodeWithText("Alabaster").assertIsDisplayed().performClick()
        assertEquals(MobileThemeMode.ALABASTER, selectedTheme)
    }

    @Test
    fun `settings offline enables export warning while disabling import and clear`() {
        var exported = false
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.Disconnected,
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = { exported = true },
                    onImportClick = {},
                    onClearConfirmed = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Reminders"))
        composeRule.onNodeWithText("Reminders").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Phone notification"))
        composeRule.onNodeWithText("Phone notification").assertIsDisplayed()
        composeRule.onNodeWithText("Persistent tracking notification").assertIsDisplayed().assertIsEnabled()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Import JSON"))
        composeRule.onNodeWithText("Import JSON").assertIsNotEnabled()
        composeRule.onNodeWithText("Export JSON").assertIsEnabled().performClick()
        composeRule.onNodeWithText("Unencrypted export").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        assertTrue(exported)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Clear all data"))
        composeRule.onNodeWithText("Clear all data").assertIsNotEnabled()
    }

    @Test
    fun `settings import asks confirmation before launching picker`() {
        var importLaunched = false
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = { importLaunched = true },
                    onClearConfirmed = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Reminders"))
        composeRule.onNodeWithText("Reminders").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Import JSON"))
        composeRule.onNodeWithText("Import JSON").assertIsEnabled().performClick()
        assertEquals(false, importLaunched)
        composeRule.onNodeWithText("Import JSON backup").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").performClick()
        assertTrue(importLaunched)
    }

    @Test
    fun `autonomous settings clear dialog displays phone-only copy`() {
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.AutonomousLocal,
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Clear all data"))
        composeRule.onNodeWithText("Clear all data").performClick()
        composeRule.onNodeWithText("All sessions and spermograms will be erased from this phone.").assertIsDisplayed()
    }

    @Test
    fun `settings companion mode renders offline watch update card and confirmation dialog`() {
        var confirmed = false
        val watchInfo = WatchAppInfo(
            packageName = "com.diabb.precioustracker.debug",
            versionName = "2.5.0",
            versionCode = 250L,
            signingCertSha256 = "abc123",
            canRequestPackageInstalls = true,
        )
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        isCompanionMode = true,
                        nearbyWatchConnected = true,
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                        watchUpdate = WatchUpdateUiState(
                            watchInfo = watchInfo,
                        ),
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                    onConfirmSendWatchApk = { confirmed = true },
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Watch update (offline)"))
        composeRule.onNodeWithText("Installed on watch: v2.5.0 (250)").assertIsDisplayed()
        assertEquals(false, confirmed)
    }

    @Test
    fun `settings watch update confirmation dialog sends apk`() {
        var confirmed = false
        val watchInfo = WatchAppInfo(
            packageName = "com.diabb.precioustracker.debug",
            versionName = "2.5.0",
            versionCode = 250L,
            signingCertSha256 = "abc123",
            canRequestPackageInstalls = true,
        )
        val pendingApk = StagedApkInfo(
            packageName = watchInfo.packageName,
            versionName = "2.6.0",
            versionCode = 260L,
            signingCertSha256 = "abc123",
            sizeBytes = 10_000_000L,
        )
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        isCompanionMode = true,
                        nearbyWatchConnected = true,
                        connectionState = WatchConnectionState.Connected("w1", "Pixel Watch"),
                        watchUpdate = WatchUpdateUiState(
                            watchInfo = watchInfo,
                            pendingApk = pendingApk,
                        ),
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                    onConfirmSendWatchApk = { confirmed = true },
                )
            }
        }
        composeRule.onNodeWithText("Send watch update?").assertIsDisplayed()
        composeRule.onNodeWithText("Send").performClick()
        assertTrue(confirmed)
    }

    @Test
    fun `phone notification section reveals options when enabled and updates config`() {
        var updated: PersistentNotifConfig? = null
        composeRule.setContent {
            PreciousMobileTheme {
                SettingsScreen(
                    state = SettingsUiState(
                        settings = SnapshotSettings(goalHours = 15),
                        hasSnapshot = true,
                        connectionState = WatchConnectionState.Disconnected,
                        persistentNotifConfig = PersistentNotifConfig(enabled = true),
                    ),
                    onUpdateSettings = {},
                    onExportConfirmed = {},
                    onImportClick = {},
                    onClearConfirmed = {},
                    onUpdatePersistentNotifConfig = { updated = it },
                )
            }
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Show content on lock screen"))
        composeRule.onNodeWithText("Show content on lock screen").assertIsDisplayed().performClick()
        assertEquals(true, updated?.showOnLockscreen)
    }
}
