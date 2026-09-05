package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.TeamsViewModel
import com.femexfut.domain.entities.Team
import com.femexfut.domain.entities.Tournament

private val ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamsScreen(
    viewModel: TeamsViewModel,
    userRole: String? = null,
    currentUserId: String? = null,
    onOpenTeam: (teamId: String, teamName: String, isDt: Boolean) -> Unit = { _, _, _ -> }
) {
    val uiState by viewModel.uiState.collectAsState()
    val canMutate = userRole in ADMIN_ROLES
    val title = if (userRole == "DT") "Mis Equipos" else "Equipos"

    Scaffold(
        floatingActionButton = {
            if (canMutate) {
                FloatingActionButton(
                    onClick = { viewModel.toggleCreateDialog() },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Nuevo equipo")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text(
                text = title,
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

            // Filtro por torneo (chips). Solo se muestra si hay >1 torneo.
            if (uiState.tournaments.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    item {
                        FilterChip(
                            selected = uiState.selectedTournamentId == null,
                            onClick = { viewModel.filterByTournament(null) },
                            label = { Text("Todos") }
                        )
                    }
                    items(uiState.tournaments) { tournament ->
                        FilterChip(
                            selected = uiState.selectedTournamentId == tournament.id,
                            onClick = { viewModel.filterByTournament(tournament.id) },
                            label = { Text(tournament.name) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            val visibleTeams = uiState.visibleTeams
            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                visibleTeams.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                if (userRole == "DT") "No tenés equipos asignados" else "No hay equipos registrados",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            if (canMutate) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Toca + para crear tu primer equipo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
                else -> {
                    val tournamentNameById = uiState.tournaments.associate { it.id to it.name }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleTeams) { team ->
                            TeamCard(
                                team = team,
                                tournamentName = tournamentNameById[team.tournamentId],
                                dtName = team.dtName,
                                canMutate = canMutate,
                                onEdit = { viewModel.showEditDialog(team) },
                                onDelete = { viewModel.showDeleteConfirm(team.id) },
                                onReplicate = { viewModel.openReplicate(team) },
                                onClick = {
                                    onOpenTeam(team.id, team.name, team.dtUserId != null && team.dtUserId == currentUserId)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.showCreateDialog && canMutate) {
            CreateTeamDialog(
                tournaments = uiState.tournaments,
                onDismiss = { viewModel.toggleCreateDialog() },
                onCreate = { name, tournamentId, shortName ->
                    viewModel.createTeam(name = name, tournamentId = tournamentId, shortName = shortName, colors = "{}")
                }
            )
        }

        uiState.teamToEdit?.let { team ->
            if (canMutate) {
                EditTeamDialog(
                    team = team,
                    onDismiss = { viewModel.closeEditDialog() },
                    onSave = { name, shortName -> viewModel.submitEdit(name, shortName) }
                )
            }
        }

        if (uiState.deleteTargetId != null && canMutate) {
            DeleteConfirmDialog(
                onDismiss = { viewModel.closeDeleteConfirm() },
                onConfirm = { viewModel.confirmDelete() }
            )
        }

        uiState.replicateTarget?.let { source ->
            if (canMutate) {
                // Mostramos TODOS los torneos (excepto origen). Los que ya
                // tienen un equipo con el mismo nombre se ven deshabilitados
                // con etiqueta — UX más clara que ocultarlos.
                val sourceNameLower = source.name.lowercase()
                val tournamentsWithDuplicate = uiState.teams
                    .filter { it.name.lowercase() == sourceNameLower }
                    .map { it.tournamentId }
                    .toSet()
                val sourceTournamentName = uiState.tournaments.firstOrNull { it.id == source.tournamentId }?.name
                val candidates = uiState.tournaments.filter { it.id != source.tournamentId }
                ReplicateTeamDialog(
                    source = source,
                    sourceTournamentName = sourceTournamentName,
                    candidates = candidates,
                    blockedTournamentIds = tournamentsWithDuplicate,
                    error = uiState.replicateError,
                    isLoading = uiState.replicating,
                    onDismiss = { viewModel.closeReplicate() },
                    onConfirm = { targetId -> viewModel.replicateTeam(targetId) }
                )
            }
        }
    }
}

@Composable
private fun TeamCard(
    team: Team,
    tournamentName: String?,
    dtName: String?,
    canMutate: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReplicate: () -> Unit,
    onClick: () -> Unit = {}
) {
    Card(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(team.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                // Subtítulo: shortName · DT (cuando aplica)
                val sub = listOfNotNull(
                    team.shortName?.takeIf { it.isNotBlank() },
                    dtName?.let { "DT: $it" }
                ).joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                // Línea adicional con el torneo, en color primario.
                tournamentName?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (canMutate) {
                IconButton(onClick = onReplicate) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Replicar", tint = MaterialTheme.colorScheme.primary)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTeamDialog(team: Team, onDismiss: () -> Unit, onSave: (String, String?) -> Unit) {
    var name by remember { mutableStateOf(team.name) }
    var shortName by remember { mutableStateOf(team.shortName ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Equipo") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(value = shortName, onValueChange = { if (it.length <= 5) shortName = it.uppercase() }, label = { Text("Abreviatura (max 5)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onSave(name.trim(), shortName.ifBlank { null }) }, enabled = name.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun DeleteConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Eliminar?") },
        text = { Text("Esta acción no se puede deshacer.") },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Eliminar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateTeamDialog(
    tournaments: List<Tournament>,
    onDismiss: () -> Unit,
    onCreate: (name: String, tournamentId: String, shortName: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var shortName by remember { mutableStateOf("") }
    var selectedTournamentId by remember { mutableStateOf(tournaments.firstOrNull()?.id) }
    var tournamentExpanded by remember { mutableStateOf(false) }
    val selectedTournament = tournaments.firstOrNull { it.id == selectedTournamentId }
    val isValid = name.isNotBlank() && selectedTournamentId != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Equipo") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del equipo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))

                ExposedDropdownMenuBox(
                    expanded = tournamentExpanded,
                    onExpandedChange = {
                        if (tournaments.isNotEmpty()) tournamentExpanded = !tournamentExpanded
                    }
                ) {
                    OutlinedTextField(
                        value = selectedTournament?.name
                            ?: if (tournaments.isEmpty()) "No hay torneos disponibles" else "Seleccioná un torneo",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Torneo") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = tournamentExpanded) },
                        isError = tournaments.isEmpty(),
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = tournamentExpanded,
                        onDismissRequest = { tournamentExpanded = false }
                    ) {
                        tournaments.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.name) },
                                onClick = {
                                    selectedTournamentId = t.id
                                    tournamentExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = shortName,
                    onValueChange = { if (it.length <= 5) shortName = it.uppercase() },
                    label = { Text("Abreviatura (opcional, max 5)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tid = selectedTournamentId ?: return@Button
                    if (name.isNotBlank()) {
                        onCreate(name.trim(), tid, shortName.ifBlank { null })
                    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReplicateTeamDialog(
    source: Team,
    sourceTournamentName: String?,
    candidates: List<Tournament>,
    blockedTournamentIds: Set<String>,
    error: String?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val available = remember(candidates, blockedTournamentIds) {
        candidates.filter { it.id !in blockedTournamentIds }
    }
    var selectedTournamentId by remember(source.id) { mutableStateOf(available.firstOrNull()?.id) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Replicar equipo") },
        text = {
            Column {
                Text(
                    "Se duplicará \"${source.name}\" con todos sus jugadores y DT en el torneo elegido.",
                    style = MaterialTheme.typography.bodyMedium
                )
                sourceTournamentName?.let {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Origen: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                when {
                    candidates.isEmpty() -> Text(
                        "No hay otros torneos. Creá un torneo destino primero.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    available.isEmpty() -> Text(
                        "El equipo \"${source.name}\" ya existe en todos los demás torneos.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    else -> {
                        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                            OutlinedTextField(
                                value = candidates.firstOrNull { it.id == selectedTournamentId }?.name ?: "Seleccioná un torneo",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Torneo destino") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                // Disponibles primero
                                available.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text(t.name) },
                                        onClick = {
                                            selectedTournamentId = t.id
                                            expanded = false
                                        }
                                    )
                                }
                                // Bloqueados — visibles pero no seleccionables
                                candidates.filter { it.id in blockedTournamentIds }.forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text("${t.name} (ya tiene este equipo)") },
                                        enabled = false,
                                        onClick = {}
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${available.size} disponible${if (available.size != 1) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                }
                error?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedTournamentId?.let(onConfirm) },
                enabled = !isLoading && selectedTournamentId != null
            ) {
                Text(if (isLoading) "Replicando..." else "Replicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) { Text("Cancelar") }
        }
    )
}
