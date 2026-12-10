package com.diabb.precioustracker.core.designsystem

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwipeToDismissBox
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.TimeTextDefaults
import androidx.wear.compose.material3.timeTextCurvedText
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import java.time.LocalTime

private val PICKER_TOP_CLEARANCE = 14.dp

/**
 * Full-screen Wear OS wrapper for modal [androidx.wear.compose.material3.TimePicker] and
 * [androidx.wear.compose.material3.DatePicker] steps.
 *
 * - Replaces the app-level clock [TimeText] with a focused curved step label (e.g. Start / End,
 *   Morning / Evening, Date) and adds top clearance so the picker's own column heading never
 *   collides with the top bezel text.
 * - Intercepts back gestures ([NavigationBackHandler] for hardware back & API 36+ predictive back,
 *   plus [SwipeToDismissBox] on API 34-35) so dismissing a picker returns to the previous step
 *   rather than exiting the whole screen.
 */
@Composable
fun PreciousPickerScaffold(label: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val navState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = navState,
        isBackEnabled = true,
        onBackCompleted = onDismiss,
    )

    val scaffoldContent: @Composable () -> Unit = {
        val labelStyle = TimeTextDefaults.timeTextStyle(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ScreenScaffold(
            modifier = modifier,
            timeText = {},
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = PICKER_TOP_CLEARANCE),
                ) {
                    content()
                }
                TimeText {
                    timeTextCurvedText(label, style = labelStyle)
                }
            }
        }
    }

    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        key(label) {
            SwipeToDismissBox(
                onDismissed = onDismiss,
                modifier = Modifier.fillMaxSize(),
            ) { isBackground ->
                if (isBackground) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    )
                } else {
                    scaffoldContent()
                }
            }
        }
    } else {
        scaffoldContent()
    }
}

@WearPreviewDevices
@Composable
private fun PreciousPickerScaffoldPreview() {
    PreciousTheme {
        PreciousPickerScaffold(
            label = "Heure de début",
            onDismiss = {},
        ) {
            TimePicker(
                initialTime = LocalTime.of(8, 0),
                timePickerType = TimePickerType.HoursMinutes24H,
                onTimePicked = {},
            )
        }
    }
}
