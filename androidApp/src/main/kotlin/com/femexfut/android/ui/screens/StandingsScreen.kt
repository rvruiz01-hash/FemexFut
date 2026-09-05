package com.femexfut.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.StandingsViewModel
import com.femexfut.network.StandingRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandingsScreen(viewModel: StandingsViewModel) {
    val state by viewModel.uiState.collectAsState()
    var dropdownExpanded by remember { mutableStateOf(false) }
    val selectedTournament = state.tournaments.firstOrNull { it.id == state.selectedTournamentId }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            text = "Tabla de Posiciones",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (state.tournaments.isNotEmpty()) {
            ExposedDropdownMenuBox(
                expanded = dropdownExpanded,
                onExpandedChange = { dropdownExpanded = !dropdownExpanded }
            ) {
                OutlinedTextField(
                    value = selectedTournament?.name ?: "Selecciona un torneo",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Torneo") },
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    state.tournaments.forEach { t ->
                        DropdownMenuItem(
                            text = { Text(t.name) },
                            onClick = {
                                viewModel.selectTournament(t.id)
                                dropdownExpanded = false
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.error != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        state.error ?: "Error",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            state.tournaments.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No hay torneos disponibles",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
            state.selectedTournamentId == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Selecciona un torneo",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
            state.standings.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Sin resultados aun",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
            else -> {
                StandingsHeader()
                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider()
                LazyColumn {
                    itemsIndexed(state.standings) { index, standing ->
                        StandingsRow(standing, index)
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StandingsHeader() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("#", modifier = Modifier.width(28.dp), fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Text("Equipo", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium)
        StandingsHeaderCell("PJ")
        StandingsHeaderCell("PG")
        StandingsHeaderCell("PE")
        StandingsHeaderCell("PP")
        StandingsHeaderCell("GF")
        StandingsHeaderCell("GC")
        StandingsHeaderCell("DG")
        Text("PTS", modifier = Modifier.width(36.dp), fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun StandingsHeaderCell(label: String) {
    Text(label, modifier = Modifier.width(28.dp), fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
}

@Composable
private fun StandingsRow(standing: StandingRow, index: Int) {
    val bgColor = when {
        index < 2 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
        index < 4 -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.05f)
        else -> MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = Modifier.fillMaxWidth().background(bgColor).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${standing.position}", modifier = Modifier.width(28.dp),
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center)
        Text(standing.teamName, modifier = Modifier.weight(1f),
            fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium,
            maxLines = 1)
        StandingsCell("${standing.played}")
        StandingsCell("${standing.won}")
        StandingsCell("${standing.drawn}")
        StandingsCell("${standing.lost}")
        StandingsCell("${standing.goalsFor}")
        StandingsCell("${standing.goalsAgainst}")
        StandingsCell(
            "${if (standing.goalDifference > 0) "+" else ""}${standing.goalDifference}",
            color = when {
                standing.goalDifference > 0 -> MaterialTheme.colorScheme.primary
                standing.goalDifference < 0 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            }
        )
        Text(
            "${standing.points}",
            modifier = Modifier.width(36.dp),
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun StandingsCell(value: String, color: androidx.compose.ui.graphics.Color? = null) {
    Text(value, modifier = Modifier.width(28.dp),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        color = color ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
}
