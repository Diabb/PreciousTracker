package com.diabb.precioustracker.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.diabb.precioustracker.R
import com.diabb.precioustracker.data.SpermTestResult
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun MedicalScreen(
    viewModel: MedicalViewModel,
    onAddTest: () -> Unit,
) {
    val results by viewModel.results.collectAsState()
    val daysUntilNext by viewModel.daysUntilNextTest.collectAsState()
    val nextTestDate by viewModel.nextTestDate.collectAsState()
    val scrollState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    var showAdjustDialog by remember { mutableStateOf(false) }
    var testToDelete by remember { mutableStateOf<SpermTestResult?>(null) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault()) }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        visible = testToDelete != null,
        onDismissRequest = { testToDelete = null },
        title = {
            Text(
                text = stringResource(R.string.medical_delete_confirm),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            testToDelete?.let { test ->
                Text(
                    text = dateFormatter.format(test.date.atZone(ZoneId.systemDefault())),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    testToDelete?.let { viewModel.deleteResult(it.id) }
                    testToDelete = null
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(text = stringResource(R.string.medical_delete))
            }
        },
        dismissButton = {
            FilledTonalButton(onClick = { testToDelete = null }) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )

    MedicalAdjustDialog(
        visible = showAdjustDialog,
        nextTestDate = nextTestDate,
        fallbackDate = viewModel.getFallbackDate(),
        dateFormatter = dateFormatter,
        onAdjustDate = { viewModel.setNextTestDate(it) },
        onResetAuto = {
            viewModel.resetNextTestDateToAuto()
            showAdjustDialog = false
        },
        onClose = { showAdjustDialog = false },
    )

    ScreenScaffold(scrollState = scrollState) { padding ->
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            ScalingLazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize().padding(padding).focusRequester(focusRequester),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    ListHeader {
                        Text(
                            stringResource(R.string.medical_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                item {
                    MedicalAddTestButton(onClick = onAddTest)
                }

                item {
                    MedicalNextTestCard(
                        daysUntilNext = daysUntilNext,
                        onAdjustDate = { showAdjustDialog = true },
                    )
                }

                if (results.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.fillMaxWidth(0.9f).padding(vertical = 4.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Science,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(32.dp),
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.medical_no_data),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                items(results, key = { it.id }) { test ->
                    MedicalResultCard(
                        test = test,
                        dateFormatter = dateFormatter,
                        onSelect = { testToDelete = it },
                    )
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun MedicalAddTestButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        icon = {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
        modifier = Modifier.fillMaxWidth(0.85f),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Text(
            text = stringResource(R.string.medical_add),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun MedicalResultCard(
    test: SpermTestResult,
    dateFormatter: DateTimeFormatter,
    onSelect: (SpermTestResult) -> Unit,
) {
    val deleteActionLabel = stringResource(R.string.medical_delete)
    Card(
        onClick = { onSelect(test) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .semantics {
                onClick(label = deleteActionLabel, action = null)
            },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateFormatter.format(test.date.atZone(ZoneId.systemDefault())),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            if (test.concentrationMillionPerMl != null) {
                Text(
                    text = stringResource(
                        R.string.medical_concentration_format,
                        test.concentrationMillionPerMl.toConcentrationString(),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            if (test.mobilityPercent != null) {
                Text(
                    text = stringResource(R.string.medical_mobility_format, test.mobilityPercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun nextTestDisplayText(daysUntilNext: Long?): String =
    when {
        daysUntilNext == null -> stringResource(R.string.medical_no_reference_test)
        daysUntilNext >= 0 -> stringResource(R.string.medical_next_test, daysUntilNext)
        else -> stringResource(R.string.medical_test_overdue)
    }

@Composable
private fun MedicalNextTestCard(
    daysUntilNext: Long?,
    onAdjustDate: () -> Unit,
) {
    val isUrgent = daysUntilNext != null && daysUntilNext <= 7
    Card(
        onClick = onAdjustDate,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = if (isUrgent) Icons.Default.Notifications else Icons.Default.Schedule,
                contentDescription = null,
                tint = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = nextTestDisplayText(daysUntilNext),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun MedicalAdjustDialog(
    visible: Boolean,
    nextTestDate: Instant?,
    fallbackDate: Instant,
    dateFormatter: DateTimeFormatter,
    onAdjustDate: (Instant) -> Unit,
    onResetAuto: () -> Unit,
    onClose: () -> Unit,
) {
    val effectiveDate = nextTestDate ?: fallbackDate
    val formattedDate = dateFormatter.format(effectiveDate.atZone(ZoneId.systemDefault()))

    AlertDialog(
        visible = visible,
        onDismissRequest = onClose,
        title = {
            Text(
                text = stringResource(R.string.medical_adjust_title),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
        },
        edgeButton = {
            AlertDialogDefaults.EdgeButton(onClick = onClose) {
                Text(text = stringResource(R.string.medical_close))
            }
        },
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = { onAdjustDate(effectiveDate.minus(7, ChronoUnit.DAYS)) },
                ) {
                    Text(
                        text = stringResource(R.string.medical_adjust_minus_days),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = { onAdjustDate(effectiveDate.plus(7, ChronoUnit.DAYS)) },
                ) {
                    Text(
                        text = stringResource(R.string.medical_adjust_plus_days),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        item {
            FilledTonalButton(
                onClick = onResetAuto,
                modifier = Modifier.fillMaxWidth(0.9f),
            ) {
                Text(
                    text = stringResource(R.string.medical_reset_auto),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun Double.toConcentrationString(): String =
    if (this % 1.0 == 0.0) toInt().toString() else toString()
