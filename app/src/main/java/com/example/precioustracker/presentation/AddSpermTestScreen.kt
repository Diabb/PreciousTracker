package com.example.precioustracker.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.*
import com.example.precioustracker.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun AddSpermTestScreen(
    viewModel: MedicalViewModel,
    onDone: () -> Unit
) {
    val scrollState = rememberScalingLazyListState()
    var concentrationText by remember { mutableStateOf("50.0") }
    var mobilityText by remember { mutableStateOf("60") }
    var abstinenceText by remember { mutableStateOf("3") }
    var noteText by remember { mutableStateOf("") }
    
    val scope = rememberCoroutineScope()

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
            
            item {
                Text(
                    text = stringResource(R.string.medical_concentration),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            item {
                Button(
                    onClick = {
                        val current = concentrationText.toDoubleOrNull() ?: 50.0
                        concentrationText = ((current + 5.0).coerceAtMost(200.0)).toString()
                    },
                    modifier = Modifier.fillMaxWidth(0.8f)
                ) {
                    Text(text = "$concentrationText M/mL", style = MaterialTheme.typography.titleSmall)
                }
            }

            item {
                Text(
                    text = stringResource(R.string.medical_mobility),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            item {
                Button(
                    onClick = {
                        val current = mobilityText.toIntOrNull() ?: 60
                        mobilityText = ((current + 5).coerceAtMost(100)).toString()
                    },
                    modifier = Modifier.fillMaxWidth(0.8f)
                ) {
                    Text(text = "$mobilityText %", style = MaterialTheme.typography.titleSmall)
                }
            }

            item {
                Text(
                    text = stringResource(R.string.medical_abstinence),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            item {
                Button(
                    onClick = {
                        val current = abstinenceText.toIntOrNull() ?: 3
                        abstinenceText = ((current + 1).coerceAtMost(10)).toString()
                    },
                    modifier = Modifier.fillMaxWidth(0.8f)
                ) {
                    Text(text = "$abstinenceText jours", style = MaterialTheme.typography.titleSmall)
                }
            }

            item {
                Button(
                    onClick = {
                        val conc = concentrationText.toDoubleOrNull()
                        val mob = mobilityText.toIntOrNull()
                        val abs = abstinenceText.toIntOrNull()
                        val now = Instant.now()
                        viewModel.addResult(now, conc, mob, abs, noteText)
                        onDone()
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
