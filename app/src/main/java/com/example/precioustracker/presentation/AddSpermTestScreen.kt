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
import kotlinx.coroutines.launch

@Composable
fun AddSpermTestScreen(
    viewModel: MedicalViewModel,
    onDone: () -> Unit,
) {
    val scrollState = rememberScalingLazyListState()
    var daysAgo by remember { mutableIntStateOf(0) }
    var concentration by remember { mutableDoubleStateOf(0.0) }
    var mobility by remember { mutableIntStateOf(0) }
    var abstinence by remember { mutableIntStateOf(0) }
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

            // Jour du test
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = stringResource(R.string.medical_date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(0.9f),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { daysAgo = (daysAgo - 1).coerceAtLeast(0) }, modifier = Modifier.size(40.dp)) { Text("−") }
                        Text(if (daysAgo == 0) "Aujourd'hui" else "Il y a $daysAgo j", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        Button(onClick = { daysAgo = (daysAgo + 1).coerceAtMost(30) }, modifier = Modifier.size(40.dp)) { Text("+") }
                    }
                }
            }

            // Concentration (pas de 5, 0-200)
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = stringResource(R.string.medical_concentration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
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
                    Text(text = stringResource(R.string.medical_mobility), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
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

            // Abstinence (pas de 1, 0-15)
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = stringResource(R.string.medical_abstinence), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(0.9f),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { abstinence = (abstinence - 1).coerceAtLeast(0) }, modifier = Modifier.size(40.dp)) { Text("−") }
                        Text("$abstinence jours", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        Button(onClick = { abstinence = (abstinence + 1).coerceAtMost(15) }, modifier = Modifier.size(40.dp)) { Text("+") }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        scope.launch {
                            viewModel.addResult(daysAgo, concentration, mobility, abstinence)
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
