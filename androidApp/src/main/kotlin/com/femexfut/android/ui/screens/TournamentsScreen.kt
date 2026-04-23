package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.TournamentsViewModel
import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import com.femexfut.domain.entities.TournamentStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TournamentsScreen(viewModel: TournamentsViewModel) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.toggleCreateDialog() },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Nuevo torneo")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text(
                text = "Torneos",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.tournaments.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.EmojiEvents, contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("No hay torneos registrados",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Toca + para crear tu primer torneo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(uiState.tournaments) { tournament ->
                        TournamentCard(
                            tournament = tournament,
                            onEdit = { viewModel.showEditDialog(tournament) },
                            onDelete = { viewModel.showDeleteConfirm(tournament.id) }
                        )
                    }
                }
            }
        }

        if (uiState.showCreateDialog) {
            CreateTournamentDialog(
                onDismiss = { viewModel.toggleCreateDialog() },
                onCreate = { name, format -> viewModel.createTournament(name, format, null, null) }
            )
        }

        uiState.tournamentToEdit?.let { tournament ->
            EditTournamentDialog(
                tournament = tournament,
                onDismiss = { viewModel.closeEditDialog() },
                onSave = { name, format -> viewModel.submitEdit(name, format) }
            )
        }

        if (uiState.deleteTargetId != null) {
            AlertDialog(
                onDismissRequest = { viewModel.closeDeleteConfirm() },
                title = { Text("¿Eliminar torneo?") },
                text = { Text("Esta acción no se puede deshacer.") },
                confirmButton = {
                    Button(onClick = { viewModel.confirmDelete() }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Eliminar") }
                },
                dismissButton = { TextButton(onClick = { viewModel.closeDeleteConfirm() }) { Text("Cancelar") } }
            )
        }
    }
}

@Composable
fun TournamentCard(tournament: Tournament, onEdit: () -> Unit = {}, onDelete: () -> Unit = {}) {
    val statusColor = when (tournament.status) {
        TournamentStatus.DRAFT -> MaterialTheme.colorScheme.outline
        TournamentStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        TournamentStatus.FINISHED -> MaterialTheme.colorScheme.tertiary
        TournamentStatus.CANCELLED -> MaterialTheme.colorScheme.error
    }
    val statusLabel = when (tournament.status) {
        TournamentStatus.DRAFT -> "Borrador"
        TournamentStatus.ACTIVE -> "Activo"
        TournamentStatus.FINISHED -> "Finalizado"
        TournamentStatus.CANCELLED -> "Cancelado"
    }
    val formatLabel = when (tournament.format) {
        TournamentFormat.LEAGUE -> "Liga"
        TournamentFormat.KNOCKOUT -> "Eliminación directa"
        TournamentFormat.GROUP_STAGE -> "Fase de grupos"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tournament.name, fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(formatLabel, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = MaterialTheme.shapes.small, color = statusColor.copy(alpha = 0.15f)) {
                        Text(statusLabel, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = statusColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (tournament.startDate != null || tournament.endDate != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "${tournament.startDate ?: "?"} — ${tournament.endDate ?: "?"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTournamentDialog(
    tournament: Tournament,
    onDismiss: () -> Unit,
    onSave: (String, TournamentFormat) -> Unit
) {
    var name by remember { mutableStateOf(tournament.name) }
    var selectedFormat by remember { mutableStateOf(tournament.format) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Torneo") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre del torneo") }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(16.dp))
                Text("Formato", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TournamentFormat.entries.forEach { format ->
                        val label = when (format) { TournamentFormat.LEAGUE -> "Liga"; TournamentFormat.KNOCKOUT -> "Eliminación"; TournamentFormat.GROUP_STAGE -> "Grupos" }
                        FilterChip(selected = selectedFormat == format, onClick = { selectedFormat = format }, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onSave(name.trim(), selectedFormat) }, enabled = name.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTournamentDialog(onDismiss: () -> Unit, onCreate: (String, TournamentFormat) -> Unit) {
    var name by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf(TournamentFormat.LEAGUE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Torneo") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nombre del torneo") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("Formato", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TournamentFormat.entries.forEach { format ->
                        val label = when (format) {
                            TournamentFormat.LEAGUE -> "Liga"
                            TournamentFormat.KNOCKOUT -> "Eliminación"
                            TournamentFormat.GROUP_STAGE -> "Grupos"
                        }
                        FilterChip(
                            selected = selectedFormat == format,
                            onClick = { selectedFormat = format },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onCreate(name, selectedFormat) },
                enabled = name.isNotBlank()) {
                Text("Crear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
