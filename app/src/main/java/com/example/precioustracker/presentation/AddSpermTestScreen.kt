package com.example.precioustracker.presentation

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.example.precioustracker.R
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AddSpermTestScreen(
    viewModel: MedicalViewModel,
    onDone: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var concentration by remember { mutableDoubleStateOf(0.0) }
    var mobility by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault()) }

    if (showDatePicker) {
        DatePicker(
            initialDate = selectedDate,
            onDatePicked = { date ->
                selectedDate = if (date.isAfter(LocalDate.now())) LocalDate.now() else date
                showDatePicker = false
            }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                ListHeader {
                    Text(
                        text = stringResource(R.string.medical_add),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Date du test
            item {
                val dateText = remember(selectedDate) {
                    val today = LocalDate.now()
                    if (selectedDate == today) {
                        "Aujourd'hui (${dateFormatter.format(selectedDate)})"
                    } else {
                        dateFormatter.format(selectedDate)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.medical_date),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = { showDatePicker = true },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(0.9f)
                    ) {
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Concentration (pas de 5, 0-200)
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.medical_concentration),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(0.9f),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { concentration = (concentration - 5.0).coerceAtLeast(0.0) }, modifier = Modifier.size(40.dp)) { Text("−") }
                        Text("$concentration M/mL", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        Button(onClick = { concentration = (concentration + 5.0).coerceAtMost(200.0) }, modifier = Modifier.size(40.dp)) { Text("+") }
                    }
                }
            }

            // Mobilité (pas de 5, 0-100)
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.medical_mobility),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(0.9f),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { mobility = (mobility - 5).coerceAtLeast(0) }, modifier = Modifier.size(40.dp)) { Text("−") }
                        Text("$mobility %", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        Button(onClick = { mobility = (mobility + 5).coerceAtMost(100) }, modifier = Modifier.size(40.dp)) { Text("+") }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.addResult(selectedDate, concentration, mobility)
                            onDone()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(0.8f).padding(top = 8.dp)
                ) {
                    Text(text = "Enregistrer", style = MaterialTheme.typography.labelMedium)
                }
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
