package com.diabb.precioustracker.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.feature.MoreTestTags
import com.diabb.precioustracker.feature.medical.MedicalAction
import com.diabb.precioustracker.feature.medical.MedicalViewModel

@Composable
fun MoreRoute(onOpenMedical: () -> Unit, onOpenSettings: () -> Unit, medicalViewModel: MedicalViewModel = hiltViewModel()) {
    val medicalState by medicalViewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        medicalViewModel.onAction(MedicalAction.Refresh)
    }
    MoreScreen(
        daysUntilNextTest = medicalState.daysUntilNextTest,
        onOpenMedical = onOpenMedical,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
fun MoreScreen(daysUntilNextTest: Long?, onOpenMedical: () -> Unit, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val scrollState = rememberScrollState()
    val secondaryLabel = when {
        daysUntilNextTest == null -> stringResource(R.string.hub_medical_none)
        daysUntilNextTest < 0 -> stringResource(R.string.hub_medical_overdue)
        else -> stringResource(R.string.hub_medical_next_in, daysUntilNextTest)
    }

    ScreenScaffold(
        scrollState = scrollState,
        modifier = modifier,
        scrollIndicator = {
            if (scrollState.maxValue > 0 && !LocalScrollCaptureInProgress.current) {
                ScrollIndicator(state = scrollState)
            }
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState)
                .padding(contentPadding)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.hub_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )

            Spacer(modifier = Modifier.height(10.dp))

            FilledTonalButton(
                onClick = onOpenMedical,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MoreTestTags.MEDICAL_BUTTON),
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_science),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                secondaryLabel = {
                    Text(
                        text = secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            ) {
                Text(
                    text = stringResource(R.string.hub_medical),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            FilledTonalButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MoreTestTags.SETTINGS_BUTTON),
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                },
            ) {
                Text(
                    text = stringResource(R.string.hub_settings),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@WearPreviewDevices
@Composable
private fun MoreScreenPreview() {
    PreciousTheme {
        MoreScreen(
            daysUntilNextTest = 34L,
            onOpenMedical = {},
            onOpenSettings = {},
        )
    }
}
