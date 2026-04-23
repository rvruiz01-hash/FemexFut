package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.PlayersViewModel
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.Team

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayersScreen(viewModel: PlayersViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val canCreate = uiState.teams.isNotEmpty()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (canCreate) viewModel.toggleCreateDialog()
                },
                containerColor = if (canCreate) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                }
            ) {
                Icon(Icons.Default.Add, contentDescription = "Nuevo jugador")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text(
                text = "Jugadores",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))

            uiState.error?.let { errorMsg ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            errorMsg,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { viewModel.clearError() }) {
                            Text("Ocultar")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Team filter chips
            if (uiState.teams.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    item {
                        FilterChip(
                            selected = uiState.selectedTeamId == null,
                            onClick = { viewModel.filterByTeam(null) },
                            label = { Text("Todos") }
                        )
                    }
                    items(uiState.teams) { team ->
                        FilterChip(
                            selected = uiState.selectedTeamId == team.id,
                            onClick = { viewModel.filterByTeam(team.id) },
                            label = { Text(team.shortName?.takeIf { it.isNotBlank() } ?: team.name) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.players.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "No hay jugadores registrados",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                if (canCreate) {
                                    "Toca + para registrar tu primer jugador"
                                } else {
                                    "Crea un equipo primero para poder registrar jugadores"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.players) { player ->
                            PlayerCard(
                                player = player,
                                teamName = uiState.teams.firstOrNull { it.id == player.teamId }?.name,
                                onEdit = { viewModel.showEditDialog(player) },
                                onDelete = { viewModel.showDeleteConfirm(player.id) }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.showCreateDialog && canCreate) {
            CreatePlayerDialog(
                teams = uiState.teams,
                preselectedTeamId = uiState.selectedTeamId,
                onDismiss = { viewModel.toggleCreateDialog() },
                onCreate = { name, teamId, position, jerseyNumber, curp ->
                    viewModel.createPlayer(name = name, teamId = teamId, position = position, jerseyNumber = jerseyNumber, curp = curp)
                }
            )
        }

        uiState.playerToEdit?.let { player ->
            EditPlayerDialog(
                player = player,
                onDismiss = { viewModel.closeEditDialog() },
                onSave = { name, position, jerseyNumber, curp ->
                    viewModel.updatePlayer(name, position, jerseyNumber, curp)
                }
            )
        }

        if (uiState.deleteTargetId != null) {
            AlertDialog(
                onDismissRequest = { viewModel.closeDeleteConfirm() },
                title = { Text("¿Eliminar jugador?") },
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
private fun PlayerCard(player: Player, teamName: String?, onEdit: () -> Unit, onDelete: () -> Unit) {
    val positionLabel = when (player.position) {
        PlayerPosition.GK -> "Portero"
        PlayerPosition.DEF -> "Defensa"
        PlayerPosition.MID -> "Mediocampista"
        PlayerPosition.FWD -> "Delantero"
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Jersey number badge (or icon if missing)
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (player.jerseyNumber != null) {
                        Text(
                            player.jerseyNumber.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(player.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    listOfNotNull(positionLabel, teamName).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditPlayerDialog(
    player: Player,
    onDismiss: () -> Unit,
    onSave: (String, PlayerPosition, Int?, String?) -> Unit
) {
    var name by remember { mutableStateOf(player.name) }
    var selectedPosition by remember { mutableStateOf(player.position) }
    var jerseyNumber by remember { mutableStateOf(player.jerseyNumber?.toString() ?: "") }
    var curp by remember { mutableStateOf(player.curp ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Jugador") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = jerseyNumber, onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 2) jerseyNumber = it },
                    label = { Text("Dorsal (opcional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Posición", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerPosition.entries.forEach { pos ->
                        val label = when (pos) { PlayerPosition.GK -> "POR"; PlayerPosition.DEF -> "DEF"; PlayerPosition.MID -> "MED"; PlayerPosition.FWD -> "DEL" }
                        FilterChip(selected = selectedPosition == pos, onClick = { selectedPosition = pos }, label = { Text(label) })
                    }
                }
                OutlinedTextField(value = curp, onValueChange = { if (it.length <= 18) curp = it.uppercase() }, label = { Text("CURP (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onSave(name.trim(), selectedPosition, jerseyNumber.toIntOrNull(), curp.ifBlank { null }) }, enabled = name.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePlayerDialog(
    teams: List<Team>,
    preselectedTeamId: String?,
    onDismiss: () -> Unit,
    onCreate: (
        name: String,
        teamId: String,
        position: PlayerPosition,
        jerseyNumber: Int?,
        curp: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var jerseyNumber by remember { mutableStateOf("") }
    var selectedTeamId by remember { mutableStateOf(preselectedTeamId ?: teams.firstOrNull()?.id) }
    var selectedPosition by remember { mutableStateOf(PlayerPosition.MID) }
    var teamMenuExpanded by remember { mutableStateOf(false) }
    var curp by remember { mutableStateOf("") }

    val selectedTeam = teams.firstOrNull { it.id == selectedTeamId }
    val isValid = name.isNotBlank() && selectedTeamId != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Jugador") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre completo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Team selector
                ExposedDropdownMenuBox(
                    expanded = teamMenuExpanded,
                    onExpandedChange = { teamMenuExpanded = !teamMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedTeam?.name ?: "Selecciona un equipo",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Equipo") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = teamMenuExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = teamMenuExpanded,
                        onDismissRequest = { teamMenuExpanded = false }
                    ) {
                        teams.forEach { team ->
                            DropdownMenuItem(
                                text = { Text(team.name) },
                                onClick = {
                                    selectedTeamId = team.id
                                    teamMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                Text("Posición", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerPosition.entries.forEach { pos ->
                        val label = when (pos) {
                            PlayerPosition.GK -> "POR"
                            PlayerPosition.DEF -> "DEF"
                            PlayerPosition.MID -> "MED"
                            PlayerPosition.FWD -> "DEL"
                        }
                        FilterChip(
                            selected = selectedPosition == pos,
                            onClick = { selectedPosition = pos },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = jerseyNumber,
                    onValueChange = { input -> if (input.all { it.isDigit() } && input.length <= 3) jerseyNumber = input },
                    label = { Text("Dorsal (opcional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = curp,
                    onValueChange = { if (it.length <= 18) curp = it.uppercase() },
                    label = { Text("CURP (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val teamId = selectedTeamId ?: return@Button
                    onCreate(
                        name.trim(),
                        teamId,
                        selectedPosition,
                        jerseyNumber.toIntOrNull(),
                        curp.ifBlank { null }
                    )
                },
                enabled = isValid
            ) {
                Text("Crear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
