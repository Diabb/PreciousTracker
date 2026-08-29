package com.example.trackerano.presentation

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.*
import com.example.trackerano.export.CsvShareIntentFactory
import kotlinx.coroutines.launch

/**
 * Écran de configuration de l'application.
 * Permet de :
 * - Définir l'objectif de port quotidien (en heures).
 * - Activer/Désactiver les notifications (Objectif et Rappels).
 * - Exporter les données au format CSV.
 * - Réinitialiser l'intégralité des données.
 */
@Composable
fun SettingsScreen(viewModel: TrackingViewModel) {
    val scrollState = rememberScalingLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var isExporting by remember { mutableStateOf(false) }

    ScreenScaffold(scrollState = scrollState) { padding ->
        ScalingLazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                ListHeader {
                    Text("RÉGLAGES", color = MaterialTheme.colorScheme.primary)
                }
            }

            // --- SECTION OBJECTIF ---
            item {
                Text(
                    "OBJECTIF", 
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            item {
                var goalHours by remember { mutableStateOf(viewModel.getGoalHours()) }
                Row(
                    modifier = Modifier.fillMaxWidth(0.9f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            if (goalHours > 1) {
                                goalHours--
                                viewModel.setGoalHours(goalHours)
                            }
                        },
                        enabled = !isExporting,
                        modifier = Modifier.size(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) { Text("−", style = MaterialTheme.typography.titleMedium) }

                    Text(
                        text = "${goalHours}h",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    Button(
                        onClick = {
                            if (goalHours < 24) {
                                goalHours++
                                viewModel.setGoalHours(goalHours)
                            }
                        },
                        enabled = !isExporting,
                        modifier = Modifier.size(40.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                }
            }

            // --- SECTION NOTIFICATIONS ---
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "NOTIFICATIONS", 
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            item {
                var goalNotif by remember { mutableStateOf(viewModel.isGoalNotifEnabled()) }
                CheckboxButton(
                    checked = goalNotif,
                    onCheckedChange = { checked ->
                        goalNotif = checked
                        viewModel.setGoalNotifEnabled(checked)
                    },
                    enabled = !isExporting,
                    label = { Text("Objectif atteint") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                var reminderNotif by remember { mutableStateOf(viewModel.isReminderNotifEnabled()) }
                CheckboxButton(
                    checked = reminderNotif,
                    onCheckedChange = { checked ->
                        reminderNotif = checked
                        viewModel.setReminderNotifEnabled(checked)
                    },
                    enabled = !isExporting,
                    label = { Text("Rappel de pause") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // --- SECTION THÈME ---
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "APPARENCE", 
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            item {
                val themeMode by viewModel.themeState.collectAsState()
                val isDark = themeMode == com.example.trackerano.data.GoalPreferences.THEME_DARK
                
                SwitchButton(
                    checked = isDark,
                    onCheckedChange = { viewModel.toggleTheme() },
                    label = { Text(if (isDark) "Mode Sombre" else "Mode Clair") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // --- SECTION DONNÉES ---
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "DONNÉES", 
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            isExporting = true
                            try {
                                val file = viewModel.exportDataToFile(context)
                                if (file != null) {
                                    try {
                                        val intent = CsvShareIntentFactory.createShareIntent(context, file)
                                        context.startActivity(intent)
                                    } catch (e: ActivityNotFoundException) {
                                        Toast.makeText(context, "Aucune app de partage", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, "Rien à exporter", Toast.LENGTH_SHORT).show()
                                }
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Text("Exporter CSV", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            item {
                var showConfirm by remember { mutableStateOf(false) }
                if (!showConfirm) {
                    Button(
                        onClick = { showConfirm = true },
                        enabled = !isExporting,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text("Supprimer tout", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = { viewModel.clearAllData(); showConfirm = false },
                            enabled = !isExporting,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) { Text("OUI") }
                        Button(
                            onClick = { showConfirm = false },
                            enabled = !isExporting,
                            modifier = Modifier.weight(1f)
                        ) { Text("NON") }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
