package com.diabb.precioustracker.feature.medical

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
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
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.SpermConcentrationLevel
import com.diabb.precioustracker.core.domain.SpermTest
import com.diabb.precioustracker.core.domain.WearEngine
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val SHIFT_WEEK_DAYS = 7L

@Composable
fun MedicalRoute(onAddTest: () -> Unit, viewModel: MedicalViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onAction(MedicalAction.Refresh)
    }
    MedicalScreen(
        uiState = uiState,
        onAddTest = onAddTest,
        onAction = viewModel::onAction,
    )
}

@Composable
fun MedicalScreen(uiState: MedicalUiState, onAddTest: () -> Unit, onAction: (MedicalAction) -> Unit, modifier: Modifier = Modifier) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var showAdjustDialog by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }

    if (pendingDeleteId != null) {
        AlertDialog(
            visible = true,
            onDismissRequest = { pendingDeleteId = null },
            title = {
                Text(
                    text = stringResource(R.string.medical_delete_title),
                    textAlign = TextAlign.Center,
                )
            },
            confirmButton = {
                AlertDialogDefaults.ConfirmButton(
                    onClick = {
                        val target = pendingDeleteId
                        pendingDeleteId = null
                        if (target != null) onAction(MedicalAction.DeleteTest(target))
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                )
            },
            dismissButton = {
                AlertDialogDefaults.DismissButton(
                    onClick = { pendingDeleteId = null },
                )
            },
        )
    }

    if (showAdjustDialog) {
        AdjustNextTestDialog(
            hasManualOverride = uiState.hasManualOverride,
            onDismiss = { showAdjustDialog = false },
            onShift = { delta -> onAction(MedicalAction.ShiftNextTestDays(delta)) },
            onResetAuto = {
                onAction(MedicalAction.ResetNextTestAuto)
                showAdjustDialog = false
            },
        )
    }

    ScreenScaffold(
        scrollState = columnState,
        modifier = modifier,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(state = columnState)
            }
        },
        edgeButton = {
            EdgeButton(
                onClick = onAddTest,
                buttonSize = EdgeButtonSize.Small,
                modifier = Modifier.scrollable(
                    columnState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.medical_add),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item(key = "medical_header") {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        text = stringResource(R.string.medical_title),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            item(key = "medical_countdown") {
                NextTestCard(
                    uiState = uiState,
                    dateFormatter = dateFormatter,
                    onClick = { showAdjustDialog = true },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                )
            }

            if (uiState.tests.isEmpty()) {
                item(key = "medical_empty") {
                    Text(
                        text = stringResource(R.string.medical_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 12.dp),
                    )
                }
            } else {
                items(
                    items = uiState.tests,
                    key = { it.id },
                ) { test ->
                    SpermTestCard(
                        test = test,
                        zoneId = uiState.zoneId,
                        dateFormatter = dateFormatter,
                        onDeleteClick = { pendingDeleteId = test.id },
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    )
                }
            }
        }
    }
}

@Composable
private fun NextTestCard(
    uiState: MedicalUiState,
    dateFormatter: DateTimeFormatter,
    onClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val extended = LocalPreciousColors.current
    val days = uiState.daysUntilNextTest
    val titleText = when {
        days == null -> stringResource(R.string.medical_no_reference)
        days < 0 -> stringResource(R.string.medical_test_overdue)
        else -> stringResource(R.string.medical_next_test, days)
    }
    val accent = when {
        days == null -> MaterialTheme.colorScheme.onSurfaceVariant
        days < 0 -> MaterialTheme.colorScheme.error
        else -> extended.sage
    }

    Card(
        onClick = onClick,
        enabled = uiState.nextTestDate != null,
        transformation = transformation,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
            )
            uiState.nextTestDate?.let { date ->
                Text(
                    text = date.atZone(uiState.zoneId).toLocalDate().format(dateFormatter),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SpermTestCard(
    test: SpermTest,
    zoneId: ZoneId,
    dateFormatter: DateTimeFormatter,
    onDeleteClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateLabel = test.date.atZone(zoneId).toLocalDate().format(dateFormatter)
    val level = WearEngine.classifyConcentration(test.concentrationMillionPerMl)
    Card(
        onClick = onDeleteClick,
        transformation = transformation,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                test.concentrationMillionPerMl?.let { conc ->
                    val formatted = String.format(locale, "%.1f", conc)
                    Text(
                        text = stringResource(R.string.medical_concentration_value, formatted),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                level?.let {
                    ConcentrationThresholdBadge(level = it)
                }
                test.mobilityPercent?.let { mob ->
                    Text(
                        text = stringResource(R.string.medical_mobility_value, mob),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                test.abstinenceDays?.let { days ->
                    Text(
                        text = stringResource(R.string.medical_abstinence_value, days),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.action_delete),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ConcentrationThresholdBadge(level: SpermConcentrationLevel) {
    val extended = LocalPreciousColors.current
    val (labelRes, containerColor, contentColor) = when (level) {
        SpermConcentrationLevel.CONTRACEPTIVE -> Triple(
            R.string.medical_level_contraceptive,
            extended.sageContainer,
            extended.sage,
        )
        SpermConcentrationLevel.INTERMEDIATE -> Triple(
            R.string.medical_level_intermediate,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
        )
        SpermConcentrationLevel.NORMAL -> Triple(
            R.string.medical_level_normal,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Box(
        modifier = Modifier
            .padding(top = 3.dp, bottom = 2.dp)
            .background(containerColor, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AdjustNextTestDialog(hasManualOverride: Boolean, onDismiss: () -> Unit, onShift: (Long) -> Unit, onResetAuto: () -> Unit) {
    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.medical_adjust_title),
                textAlign = TextAlign.Center,
            )
        },
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                FilledTonalButton(
                    onClick = { onShift(-SHIFT_WEEK_DAYS) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.medical_adjust_minus))
                }
                FilledTonalButton(
                    onClick = { onShift(SHIFT_WEEK_DAYS) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.medical_adjust_plus))
                }
            }
        }
        if (hasManualOverride) {
            item {
                FilledTonalButton(
                    onClick = onResetAuto,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.medical_reset_auto))
                }
            }
        }
        item {
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.action_close))
            }
        }
    }
}

@WearPreviewDevices
@Composable
private fun MedicalScreenPreview() {
    PreciousTheme {
        MedicalScreen(
            uiState = MedicalUiState(
                tests = persistentListOf(
                    SpermTest(
                        id = 1L,
                        date = Instant.parse("2026-09-30T12:00:00Z"),
                        concentrationMillionPerMl = 0.6,
                        mobilityPercent = 12,
                        abstinenceDays = 5,
                    ),
                    SpermTest(
                        id = 2L,
                        date = Instant.parse("2026-06-28T12:00:00Z"),
                        concentrationMillionPerMl = 48.2,
                        mobilityPercent = 45,
                        abstinenceDays = 7,
                    ),
                ),
                nextTestDate = Instant.parse("2026-12-29T12:00:00Z"),
                daysUntilNextTest = 31L,
                today = LocalDate.of(2026, 11, 28),
                zoneId = ZoneId.of("UTC"),
            ),
            onAddTest = {},
            onAction = {},
        )
    }
}
