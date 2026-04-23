package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.KeyboardOptions
import com.femexfut.android.ui.viewmodel.MatchesViewModel
import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchStatus
import com.femexfut.domain.entities.Team
import com.femexfut.domain.entities.Tournament

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesScreen(viewModel: MatchesViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.toggleCreateDialog() },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Nuevo partido")
            }
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Partidos",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (uiState.matches.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.SportsSoccer, contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "No hay partidos programados",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Tocá + para agregar un partido",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                            )
                        }
                    }
                } else {
                    val grouped = uiState.matches.groupBy { it.matchday ?: 0 }.toSortedMap()
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        grouped.forEach { (matchday, matches) ->
                            item {
                                Text(
                                    text = if (matchday > 0) "Jornada $matchday" else "Sin jornada",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            items(matches) { match ->
                                MatchCard(
                                    match = match,
                                    onEdit = { viewModel.showEditDialog(match) },
                                    onDelete = { viewModel.showDeleteConfirm(match.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (uiState.showCreateDialog) {
            CreateMatchDialog(
                tournaments = uiState.tournaments,
                teams = uiState.teams,
                onDismiss = { viewModel.toggleCreateDialog() },
                onCreate = { tournamentId, homeTeamId, awayTeamId, matchDate, matchday ->
                    viewModel.createMatch(tournamentId, homeTeamId, awayTeamId, matchDate, matchday)
                }
            )
        }

        uiState.matchToEdit?.let { match ->
            EditMatchDialog(
                match = match,
                onDismiss = { viewModel.closeEditDialog() },
                onSave = { matchDate, matchday, status, homeScore, awayScore ->
                    viewModel.submitEdit(matchDate, matchday, status, homeScore, awayScore)
                }
            )
        }

        if (uiState.deleteTargetId != null) {
            AlertDialog(
                onDismissRequest = { viewModel.closeDeleteConfirm() },
                title = { Text("¿Eliminar partido?") },
                text = { Text("Esta acción no se puede deshacer.") },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmDelete() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("Eliminar") }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.closeDeleteConfirm() }) { Text("Cancelar") }
                }
            )
        }
    }
}

@Composable
fun MatchCard(match: Match, onEdit: () -> Unit = {}, onDelete: () -> Unit = {}) {
    val statusColor = when (match.status) {
        MatchStatus.SCHEDULED -> MaterialTheme.colorScheme.outline
        MatchStatus.LIVE -> MaterialTheme.colorScheme.error
        MatchStatus.FINISHED -> MaterialTheme.colorScheme.primary
        MatchStatus.POSTPONED -> MaterialTheme.colorScheme.tertiary
        MatchStatus.CANCELLED -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
    }
    val statusLabel = when (match.status) {
        MatchStatus.SCHEDULED -> "Programado"
        MatchStatus.LIVE -> "EN VIVO"
        MatchStatus.FINISHED -> "Finalizado"
        MatchStatus.POSTPONED -> "Pospuesto"
        MatchStatus.CANCELLED -> "Cancelado"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (match.status == MatchStatus.LIVE)
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Status badge
            Surface(
                shape = MaterialTheme.shapes.small,
                color = statusColor.copy(alpha = 0.15f)
            ) {
                Text(
                    statusLabel,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    color = statusColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Score row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Home team
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.SportsSoccer, contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        match.homeTeamName ?: match.homeTeamId.take(8),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2
                    )
                }

                // Score
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${match.homeScore} - ${match.awayScore}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (match.status == MatchStatus.LIVE)
                            MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface
                    )
                }

                // Away team
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.SportsSoccer, contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        match.awayTeamName ?: match.awayTeamId.take(8),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2
                    )
                }
            }

            // Match date (trimmed for display)
            if (match.matchDate.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    match.matchDate.take(16).replace("T", " "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }

            // Edit / delete actions
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar",
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar",
                        tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateMatchDialog(
    tournaments: List<Tournament>,
    teams: List<Team>,
    onDismiss: () -> Unit,
    onCreate: (tournamentId: String, homeTeamId: String, awayTeamId: String, matchDate: String, matchday: Int?) -> Unit
) {
    var selectedTournament by remember { mutableStateOf(tournaments.firstOrNull()) }
    var selectedHomeTeam by remember { mutableStateOf<Team?>(null) }
    var selectedAwayTeam by remember { mutableStateOf<Team?>(null) }
    // Fecha y hora separadas para que el usuario no tenga que escribir ISO-8601
    var dateText by remember { mutableStateOf("") }   // "2026-05-10"
    var timeText by remember { mutableStateOf("15:00") } // "15:00"
    var matchdayText by remember { mutableStateOf("") }

    var tournamentExpanded by remember { mutableStateOf(false) }
    var homeExpanded by remember { mutableStateOf(false) }
    var awayExpanded by remember { mutableStateOf(false) }

    val isValid = selectedTournament != null &&
            selectedHomeTeam != null &&
            selectedAwayTeam != null &&
            selectedHomeTeam?.id != selectedAwayTeam?.id &&
            dateText.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Partido") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {

                // Torneo
                ExposedDropdownMenuBox(
                    expanded = tournamentExpanded,
                    onExpandedChange = { tournamentExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedTournament?.name ?: "Seleccioná un torneo",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Torneo") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = tournamentExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = tournamentExpanded,
                        onDismissRequest = { tournamentExpanded = false }
                    ) {
                        tournaments.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.name) },
                                onClick = { selectedTournament = t; tournamentExpanded = false }
                            )
                        }
                    }
                }

                // Equipo local
                ExposedDropdownMenuBox(
                    expanded = homeExpanded,
                    onExpandedChange = { homeExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedHomeTeam?.name ?: "Equipo local",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Local") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = homeExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = homeExpanded,
                        onDismissRequest = { homeExpanded = false }
                    ) {
                        teams.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.name) },
                                onClick = { selectedHomeTeam = t; homeExpanded = false }
                            )
                        }
                    }
                }

                // Equipo visitante
                ExposedDropdownMenuBox(
                    expanded = awayExpanded,
                    onExpandedChange = { awayExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedAwayTeam?.name ?: "Equipo visitante",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Visitante") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = awayExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = awayExpanded,
                        onDismissRequest = { awayExpanded = false }
                    ) {
                        teams.filter { it.id != selectedHomeTeam?.id }.forEach { t ->
                            DropdownMenuItem(
                                text = { Text(t.name) },
                                onClick = { selectedAwayTeam = t; awayExpanded = false }
                            )
                        }
                    }
                }

                // Fecha y hora por separado
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Fecha") },
                        placeholder = { Text("2026-05-10") },
                        modifier = Modifier.weight(1.6f),
                        singleLine = true,
                        isError = dateText.isNotBlank() && !dateText.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("Hora") },
                        placeholder = { Text("15:00") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                // Jornada (opcional)
                OutlinedTextField(
                    value = matchdayText,
                    onValueChange = { if (it.all { c -> c.isDigit() }) matchdayText = it },
                    label = { Text("Jornada (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = selectedTournament ?: return@Button
                    val home = selectedHomeTeam ?: return@Button
                    val away = selectedAwayTeam ?: return@Button
                    // Armar ISO-8601: "2026-05-10T15:00:00Z"
                    val time = if (timeText.length == 5) "${timeText}:00" else timeText
                    val matchDate = "${dateText}T${time}Z"
                    onCreate(t.id, home.id, away.id, matchDate, matchdayText.toIntOrNull())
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
private fun EditMatchDialog(
    match: Match,
    onDismiss: () -> Unit,
    onSave: (matchDate: String, matchday: Int?, status: String, homeScore: Int, awayScore: Int) -> Unit
) {
    // Parse existing date/time
    val existingDate = match.matchDate.take(10)
    val existingTime = if (match.matchDate.length >= 16) match.matchDate.substring(11, 16) else "15:00"

    var dateText by remember { mutableStateOf(existingDate) }
    var timeText by remember { mutableStateOf(existingTime) }
    var matchdayText by remember { mutableStateOf(match.matchday?.toString() ?: "") }
    var selectedStatus by remember { mutableStateOf(match.status.name) }
    var homeScoreText by remember { mutableStateOf(match.homeScore.toString()) }
    var awayScoreText by remember { mutableStateOf(match.awayScore.toString()) }

    val statusOptions = listOf("SCHEDULED", "LIVE", "FINISHED", "POSTPONED", "CANCELLED")
    val statusLabels = mapOf(
        "SCHEDULED" to "Programado", "LIVE" to "En Vivo", "FINISHED" to "Finalizado",
        "POSTPONED" to "Pospuesto", "CANCELLED" to "Cancelado"
    )

    val isValid = dateText.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Partido") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Teams (read-only display)
                Text(
                    "${match.homeTeamName ?: match.homeTeamId.take(8)} vs ${match.awayTeamName ?: match.awayTeamId.take(8)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                // Date + Time
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Fecha") },
                        placeholder = { Text("2026-05-10") },
                        modifier = Modifier.weight(1.6f),
                        singleLine = true,
                        isError = dateText.isNotBlank() && !dateText.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("Hora") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                // Scores
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = homeScoreText,
                        onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 2) homeScoreText = it },
                        label = { Text("Local") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                    OutlinedTextField(
                        value = awayScoreText,
                        onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 2) awayScoreText = it },
                        label = { Text("Visitante") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                }

                // Jornada
                OutlinedTextField(
                    value = matchdayText,
                    onValueChange = { if (it.all { c -> c.isDigit() }) matchdayText = it },
                    label = { Text("Jornada (opcional)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )

                // Status
                Text("Estado", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(statusOptions) { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            label = { Text(statusLabels[status] ?: status, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isValid) return@Button
                    val time = if (timeText.length == 5) "${timeText}:00" else timeText
                    val matchDate = "${dateText}T${time}Z"
                    onSave(
                        matchDate,
                        matchdayText.toIntOrNull(),
                        selectedStatus,
                        homeScoreText.toIntOrNull() ?: 0,
                        awayScoreText.toIntOrNull() ?: 0
                    )
                },
                enabled = isValid
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
