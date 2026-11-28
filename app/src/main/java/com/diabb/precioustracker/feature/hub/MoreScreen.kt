package com.diabb.precioustracker.feature.hub

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.feature.MoreTestTags
import com.diabb.precioustracker.feature.medical.MedicalViewModel

@Composable
fun MoreRoute(
    onOpenMedical: () -> Unit,
    onOpenSettings: () -> Unit,
    medicalViewModel: MedicalViewModel = hiltViewModel(),
) {
    val medicalState by medicalViewModel.uiState.collectAsStateWithLifecycle()
    MoreScreen(
        daysUntilNextTest = medicalState.daysUntilNextTest,
        onOpenMedical = onOpenMedical,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
fun MoreScreen(
    daysUntilNextTest: Long?,
    onOpenMedical: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = columnState,
        modifier = modifier,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(state = columnState)
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item(key = "more_header", contentType = "header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.hub_title),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item(key = "more_medical", contentType = "action") {
                val secondaryLabel = when {
                    daysUntilNextTest == null -> stringResource(R.string.hub_medical_none)
                    daysUntilNextTest < 0 -> stringResource(R.string.hub_medical_overdue)
                    else -> stringResource(R.string.hub_medical_next_in, daysUntilNextTest)
                }
                FilledTonalButton(
                    onClick = onOpenMedical,
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MoreTestTags.MEDICAL_BUTTON)
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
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
            }

            item(key = "more_settings", contentType = "action") {
                FilledTonalButton(
                    onClick = onOpenSettings,
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MoreTestTags.SETTINGS_BUTTON)
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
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
