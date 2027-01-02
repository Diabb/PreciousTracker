package com.diabb.precioustracker.feature.medical

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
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
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.CompactButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RevealValue
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwipeToReveal
import androidx.wear.compose.material3.SwipeToRevealDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.material3.rememberRevealState
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.LocalPreciousColors
import com.diabb.precioustracker.core.designsystem.PreciousDialogConfirmButton
import com.diabb.precioustracker.core.designsystem.PreciousDialogDismissButton
import com.diabb.precioustracker.core.designsystem.PreciousTheme
import com.diabb.precioustracker.core.domain.SpermConcentrationLevel
import com.diabb.precioustracker.core.domain.SpermTest
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.shared.domain.ContraceptionPhase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val SHIFT_WEEK_DAYS = 7L

@Composable
fun MedicalRoute(onAddTest: () -> Unit, onEditTest: (Long) -> Unit = {}, viewModel: MedicalViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onAction(MedicalAction.Refresh)
    }
    MedicalScreen(
        uiState = uiState,
        onAddTest = onAddTest,
        onEditTest = onEditTest,
        onAction = viewModel::onAction,
    )
}

@Composable
fun MedicalScreen(
    uiState: MedicalUiState,
    onAddTest: () -> Unit,
    onAction: (MedicalAction) -> Unit,
    modifier: Modifier = Modifier,
    onEditTest: (Long) -> Unit = {},
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var dismissRevealCounter by remember { mutableIntStateOf(0) }
    var showAdjustDialog by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }

    if (pendingDeleteId != null) {
        DeleteSpermTestDialog(
            onConfirm = {
                val target = pendingDeleteId
                pendingDeleteId = null
                if (target != null) onAction(MedicalAction.DeleteTest(target))
            },
            onDismiss = {
                pendingDeleteId = null
                dismissRevealCounter++
            },
        )
    }

    if (showAdjustDialog) {
        AdjustNextTestDialog(
            nextTestDate = uiState.nextTestDate,
            daysUntilNextTest = uiState.daysUntilNextTest,
            zoneId = uiState.zoneId,
            dateFormatter = dateFormatter,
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
    ) { contentPadding ->
        val layoutDirection = LocalLayoutDirection.current
        TransformingLazyColumn(
            state = columnState,
            contentPadding = PaddingValues(
                start = contentPadding.calculateStartPadding(layoutDirection),
                top = contentPadding.calculateTopPadding(),
                end = contentPadding.calculateEndPadding(layoutDirection),
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "medical_header", contentType = "header") {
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

            item(key = "medical_add_test", contentType = "action") {
                CompactButton(
                    onClick = onAddTest,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(CompactButtonDefaults.ExtraSmallIconSize),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(R.string.medical_add),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    transformation = SurfaceTransformation(transformationSpec),
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CompactButtonDefaults.minimumVerticalListContentPadding),
                )
            }

            item(key = "medical_countdown", contentType = "countdown") {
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
                item(key = "medical_empty", contentType = "empty") {
                    Text(
                        text = stringResource(R.string.medical_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 24.dp),
                    )
                }
            } else {
                item(key = "medical_results_header", contentType = "subheader") {
                    ResultsSectionHeader(
                        transformation = SurfaceTransformation(transformationSpec),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).transformedHeight(this, transformationSpec),
                    )
                }
                items(
                    items = uiState.tests,
                    key = { it.id },
                    contentType = { "test_card" },
                ) { test ->
                    SpermTestCard(
                        test = test,
                        zoneId = uiState.zoneId,
                        dateFormatter = dateFormatter,
                        isListScrolling = { columnState.isScrollInProgress },
                        dismissRevealCounter = dismissRevealCounter,
                        onEditClick = { onEditTest(test.id) },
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
private fun ResultsSectionHeader(transformation: SurfaceTransformation, modifier: Modifier = Modifier) {
    ListHeader(
        modifier = modifier,
        contentColor = ListHeaderDefaults.subHeaderContentColor,
        contentPadding = ListHeaderDefaults.SubHeaderContentPadding,
        transformation = transformation,
    ) {
        Text(
            text = stringResource(R.string.medical_results_section),
            style = MaterialTheme.typography.titleSmall,
        )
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

    val (phaseTextRes, phaseColor) = when (uiState.phase) {
        ContraceptionPhase.INITIATION -> R.string.medical_phase_initiation to MaterialTheme.colorScheme.primary
        ContraceptionPhase.PENDING_CONFIRMATION -> R.string.medical_phase_pending to MaterialTheme.colorScheme.primary
        ContraceptionPhase.CONFIRMED -> R.string.medical_phase_confirmed to extended.sage
    }

    Card(
        onClick = onClick,
        transformation = transformation,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(phaseTextRes),
                style = MaterialTheme.typography.labelSmall,
                color = phaseColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                textAlign = TextAlign.Center,
            )
            val date = uiState.nextTestDate
            if (date != null) {
                Text(
                    text = date.atZone(uiState.zoneId).toLocalDate().format(dateFormatter),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            } else {
                Text(
                    text = stringResource(R.string.medical_set_next_test),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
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
    isListScrolling: () -> Boolean,
    dismissRevealCounter: Int,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    transformation: SurfaceTransformation,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateLabel = test.date.atZone(zoneId).toLocalDate().format(dateFormatter)
    val level = WearEngine.classifyConcentration(test.concentrationMillionPerMl)
    val revealState = rememberRevealState()
    val scope = rememberCoroutineScope()
    val deleteLabel = stringResource(R.string.action_delete)

    LaunchedEffect(revealState) {
        snapshotFlow(isListScrolling).collect { scrolling ->
            if (scrolling && revealState.currentValue != RevealValue.Covered) {
                revealState.animateTo(RevealValue.Covered)
            }
        }
    }
    LaunchedEffect(dismissRevealCounter) {
        if (dismissRevealCounter > 0 && revealState.currentValue != RevealValue.Covered) {
            revealState.animateTo(RevealValue.Covered)
        }
    }

    SwipeToReveal(
        revealState = revealState,
        primaryAction = {
            PrimaryActionButton(
                onClick = onDeleteClick,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = deleteLabel,
                    )
                },
                text = { Text(text = deleteLabel) },
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
                modifier = Modifier.height(SwipeToRevealDefaults.LargeActionButtonHeight),
            )
        },
        onSwipePrimaryAction = onDeleteClick,
        modifier = modifier,
    ) {
        Card(
            onClick = {
                if (revealState.currentValue != RevealValue.Covered) {
                    scope.launch { revealState.animateTo(RevealValue.Covered) }
                } else {
                    onEditClick()
                }
            },
            transformation = transformation,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(deleteLabel) {
                            onDeleteClick()
                            true
                        },
                    )
                },
        ) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    level?.let {
                        ConcentrationThresholdBadge(level = it)
                    }
                }
                test.concentrationMillionPerMl?.let { conc ->
                    val formatted = String.format(locale, "%.1f", conc)
                    Text(
                        text = stringResource(R.string.medical_concentration_value, formatted),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                if (test.mobilityPercent != null || test.abstinenceDays != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        test.mobilityPercent?.let { mob ->
                            Text(
                                text = stringResource(R.string.medical_mobility_value, mob),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        test.abstinenceDays?.let { days ->
                            Text(
                                text = stringResource(R.string.medical_abstinence_short_label, days),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConcentrationThresholdBadge(level: SpermConcentrationLevel) {
    val extended = LocalPreciousColors.current
    val (labelRes, containerColor, contentColor) = when (level) {
        SpermConcentrationLevel.CONTRACEPTIVE -> Triple(
            R.string.medical_level_short_contraceptive,
            extended.sageContainer,
            extended.sage,
        )
        SpermConcentrationLevel.INTERMEDIATE -> Triple(
            R.string.medical_level_short_intermediate,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
        )
        SpermConcentrationLevel.NORMAL -> Triple(
            R.string.medical_level_short_normal,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
        )
    }
    Box(
        modifier = Modifier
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
private fun DeleteSpermTestDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.medical_delete_title),
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            PreciousDialogConfirmButton(
                onClick = onConfirm,
                contentDescription = stringResource(R.string.action_delete),
                destructive = true,
            )
        },
        dismissButton = {
            PreciousDialogDismissButton(onClick = onDismiss)
        },
    )
}

@Composable
private fun AdjustNextTestDialog(
    nextTestDate: Instant?,
    daysUntilNextTest: Long?,
    zoneId: ZoneId,
    dateFormatter: DateTimeFormatter,
    hasManualOverride: Boolean,
    onDismiss: () -> Unit,
    onShift: (Long) -> Unit,
    onResetAuto: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val extended = LocalPreciousColors.current
    val formattedDate = nextTestDate?.atZone(zoneId)?.toLocalDate()?.format(dateFormatter)
    val countdownLabel = when {
        daysUntilNextTest == null -> null
        daysUntilNextTest < 0 -> stringResource(R.string.medical_test_overdue)
        else -> stringResource(R.string.medical_next_test, daysUntilNextTest)
    }
    val previewColor = when {
        daysUntilNextTest == null -> MaterialTheme.colorScheme.onSurfaceVariant
        daysUntilNextTest < 0 -> MaterialTheme.colorScheme.error
        else -> extended.sage
    }

    AlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.medical_adjust_title),
                textAlign = TextAlign.Center,
            )
        },
        text = if (formattedDate != null) {
            {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    countdownLabel?.let { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = previewColor,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            null
        },
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onShift(-SHIFT_WEEK_DAYS)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.medical_adjust_minus))
                }
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onShift(SHIFT_WEEK_DAYS)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = stringResource(R.string.medical_adjust_plus))
                }
            }
        }
        if (hasManualOverride) {
            item {
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onResetAuto()
                    },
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
@WearPreviewFontScales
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
