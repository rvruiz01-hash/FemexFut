package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SupervisorAccount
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
import com.femexfut.android.ui.viewmodel.MatchRefereesViewModel
import com.femexfut.android.ui.viewmodel.MatchesViewModel
import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchStatus
import com.femexfut.domain.entities.Team
import com.femexfut.domain.entities.Tournament
import com.femexfut.network.ManagedUserDto
import com.femexfut.network.MatchRefereeRequestDto
import com.femexfut.network.MatchRefereeResponseDto

private val MATCH_ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesScreen(
    viewModel: MatchesViewModel,
    refereesViewModel: MatchRefereesViewModel,
    userRole: String? = null,
    currentUserId: String? = null,
    onCargarAlineacion: (matchId: String, teamId: String) -> Unit = { _, _ -> },
    onCargarCedula: (matchId: String) -> Unit = { }
) {
    val uiState by viewModel.uiState.collectAsState()
    val refsState by refereesViewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val canMutate = userRole in MATCH_ADMIN_ROLES
    val title = if (userRole == "DT") "Mis Partidos" else "Partidos"

    // Quien puede cargar el score de UN partido especifico:
    //  - admin: cualquier partido del tenant
    //  - arbitro: solo los partidos donde esta asignado (refereeUserIds del backend)
    val canScoreMatch: (Match) -> Boolean = remember(canMutate, userRole, currentUserId) {
        { m ->
            canMutate || (userRole == "ARBITRO" && currentUserId != null && m.refereeUserIds.contains(currentUserId))
        }
    }

    // Match seleccionado para asignar arbitros (solo admin)
    var refereesMatch by remember { mutableStateOf<Match?>(null) }
    // Match seleccionado para cargar score rapido (admin o arbitro asignado)
    var scoreMatch by remember { mutableStateOf<Match?>(null) }
    // Match para el cual mostrar el dialog "¿Qué equipo?" antes de navegar a la alineación
    var lineupPickerMatch by remember { mutableStateOf<Match?>(null) }

    // Determina si el current user puede cargar alineación de un partido específico
    // y para qué team(s). Devuelve la lista de team ids permitidos.
    val lineupTeamsForMatch: (Match) -> List<Pair<String, String>> = { m ->
        // Pair = (teamId, teamName/fallback)
        val homeName = m.homeTeamName ?: m.homeTeamId.take(8)
        val awayName = m.awayTeamName ?: m.awayTeamId.take(8)
        when {
            canMutate -> listOf(m.homeTeamId to homeName, m.awayTeamId to awayName)
            userRole == "ARBITRO" && currentUserId != null && m.refereeUserIds.contains(currentUserId) ->
                listOf(m.homeTeamId to homeName, m.awayTeamId to awayName)
            userRole == "DT" && currentUserId != null -> {
                // El DT carga la alineación de SU equipo. teams del state contiene dtUserId.
                val myTeams = uiState.teams.filter { it.dtUserId == currentUserId }
                buildList {
                    myTeams.firstOrNull { it.id == m.homeTeamId }?.let { add(it.id to (it.name)) }
                    myTeams.firstOrNull { it.id == m.awayTeamId }?.let { add(it.id to (it.name)) }
                }
            }
            else -> emptyList()
        }
    }

    // Cuando se guarda la asignacion, refrescamos matches para que refereeUserIds
    // se actualice (impacta a quien ve el boton de quick-score).
    LaunchedEffect(refsState.justSaved) {
        if (refsState.justSaved) {
            viewModel.refresh()
            refereesViewModel.consumeSaved()
            refereesMatch = null
        }
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (canMutate) {
                FloatingActionButton(
                    onClick = { viewModel.toggleCreateDialog() },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Nuevo partido")
                }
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
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                // Filtros (se muestran si hay al menos algo cargado)
                if (uiState.matches.isNotEmpty()) {
                    MatchFilters(
                        tournaments = uiState.tournaments,
                        availableMatchdays = uiState.availableMatchdays,
                        filterTournamentId = uiState.filterTournamentId,
                        filterMatchday = uiState.filterMatchday,
                        filterStatus = uiState.filterStatus,
                        onTournamentChange = { viewModel.filterByTournament(it) },
                        onMatchdayChange = { viewModel.filterByMatchday(it) },
                        onStatusChange = { viewModel.filterByStatus(it) }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                val visibleMatches = uiState.visibleMatches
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
                } else if (visibleMatches.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Ningún partido coincide con los filtros",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    }
                } else {
                    val grouped = visibleMatches.groupBy { it.matchday ?: 0 }.toSortedMap()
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
                                val lineupTeams = lineupTeamsForMatch(match)
                                // Cédula: admin siempre; árbitro sólo si está asignado al partido.
                                val canCargarCedula = canMutate ||
                                    (userRole == "ARBITRO" && currentUserId != null &&
                                        match.refereeUserIds.contains(currentUserId))
                                MatchCard(
                                    match = match,
                                    canMutate = canMutate,
                                    canScore = canScoreMatch(match),
                                    canCargarAlineacion = lineupTeams.isNotEmpty(),
                                    canCargarCedula = canCargarCedula,
                                    onEdit = { viewModel.showEditDialog(match) },
                                    onDelete = { viewModel.showDeleteConfirm(match.id) },
                                    onAssignReferees = {
                                        refereesMatch = match
                                        refereesViewModel.load(match.id)
                                    },
                                    onQuickScore = { scoreMatch = match },
                                    onCargarAlineacion = {
                                        if (lineupTeams.size == 1) {
                                            onCargarAlineacion(match.id, lineupTeams.first().first)
                                        } else {
                                            lineupPickerMatch = match
                                        }
                                    },
                                    onCargarCedula = { onCargarCedula(match.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (uiState.showCreateDialog && canMutate) {
            CreateMatchDialog(
                tournaments = uiState.tournaments,
                teams = uiState.teams,
                onDismiss = { viewModel.toggleCreateDialog() },
                onCreate = { tournamentId, homeTeamId, awayTeamId, matchDate, matchday, starters, subs, period, substitutesCount, requiresBackupGk, minStaff ->
                    viewModel.createMatch(tournamentId, homeTeamId, awayTeamId, matchDate, matchday, starters, subs, period, substitutesCount, requiresBackupGk, minStaff)
                }
            )
        }

        uiState.matchToEdit?.takeIf { canMutate }?.let { match ->
            EditMatchDialog(
                match = match,
                onDismiss = { viewModel.closeEditDialog() },
                onSave = { matchDate, matchday, status, homeScore, awayScore, starters, subs, period, substitutesCount, requiresBackupGk, minStaff ->
                    viewModel.submitEdit(matchDate, matchday, status, homeScore, awayScore, starters, subs, period, substitutesCount, requiresBackupGk, minStaff)
                }
            )
        }

        if (uiState.deleteTargetId != null && canMutate) {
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

        // Dialog de asignacion de arbitros (solo admin)
        refereesMatch?.takeIf { canMutate }?.let { match ->
            RefereesDialog(
                match = match,
                state = refsState,
                onDismiss = {
                    refereesMatch = null
                    refereesViewModel.reset()
                },
                onSave = { refs -> refereesViewModel.setAll(match.id, refs) }
            )
        }

        // Dialog para elegir equipo cuando admin/árbitro presiona "Cargar alineación"
        lineupPickerMatch?.let { match ->
            val teams = lineupTeamsForMatch(match)
            if (teams.size < 2) {
                lineupPickerMatch = null
            } else {
                AlertDialog(
                    onDismissRequest = { lineupPickerMatch = null },
                    title = { Text("¿Qué equipo?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Elegí el equipo cuya alineación querés cargar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            teams.forEach { (teamId, teamName) ->
                                OutlinedButton(
                                    onClick = {
                                        lineupPickerMatch = null
                                        onCargarAlineacion(match.id, teamId)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(teamName) }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { lineupPickerMatch = null }) { Text("Cancelar") } }
                )
            }
        }

        // Dialog de quick-result (admin o arbitro asignado)
        scoreMatch?.takeIf { canScoreMatch(it) }?.let { match ->
            QuickResultDialog(
                match = match,
                onDismiss = { scoreMatch = null },
                onSave = { home, away ->
                    viewModel.quickScore(match, home, away)
                    scoreMatch = null
                }
            )
        }
    }
}

@Composable
fun MatchCard(
    match: Match,
    canMutate: Boolean = true,
    canScore: Boolean = canMutate,
    canCargarAlineacion: Boolean = false,
    canCargarCedula: Boolean = false,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
    onAssignReferees: () -> Unit = {},
    onQuickScore: () -> Unit = {},
    onCargarAlineacion: () -> Unit = {},
    onCargarCedula: () -> Unit = {}
) {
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

            // Acciones: quick-score (admin o arbitro asignado), asignar arbitros + edit/delete (solo admin)
            val isInScoreableState = match.status == MatchStatus.SCHEDULED ||
                match.status == MatchStatus.LIVE || match.status == MatchStatus.FINISHED
            val showQuickScore = isInScoreableState && canScore
            if (showQuickScore || canMutate || canCargarAlineacion || canCargarCedula) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (canCargarAlineacion) {
                        IconButton(onClick = onCargarAlineacion, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Person,
                                contentDescription = "Cargar alineación",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp))
                        }
                    }
                    if (canCargarCedula) {
                        IconButton(onClick = onCargarCedula, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Description,
                                contentDescription = "Cédula arbitral",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp))
                        }
                    }
                    if (showQuickScore) {
                        IconButton(onClick = onQuickScore, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Assignment,
                                contentDescription = if (match.status == MatchStatus.FINISHED) "Editar resultado" else "Cargar resultado",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp))
                        }
                    }
                    if (canMutate) {
                        IconButton(onClick = onAssignReferees, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.SupervisorAccount, contentDescription = "Asignar arbitros",
                                tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        }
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
    }
}

// ─────────────────────────────────────────────────────────────
// Quick result dialog (admin o arbitro asignado)
// ─────────────────────────────────────────────────────────────

@Composable
private fun QuickResultDialog(
    match: Match,
    onDismiss: () -> Unit,
    onSave: (homeScore: Int, awayScore: Int) -> Unit
) {
    var home by remember { mutableStateOf(match.homeScore.toString()) }
    var away by remember { mutableStateOf(match.awayScore.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cargar resultado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${match.homeTeamName ?: match.homeTeamId.take(8)} vs ${match.awayTeamName ?: match.awayTeamId.take(8)}",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Al guardar, el partido se marca como Finalizado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = home,
                        onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 2) home = it },
                        label = { Text("Local") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                    OutlinedTextField(
                        value = away,
                        onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 2) away = it },
                        label = { Text("Visitante") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(home.toIntOrNull() ?: 0, away.toIntOrNull() ?: 0) }) {
                Text("Marcar finalizado")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// ─────────────────────────────────────────────────────────────
// Referees assignment dialog (solo admin)
// ─────────────────────────────────────────────────────────────

private val REFEREE_ROLE_KEYS = listOf("CENTRAL", "ASSISTANT_1", "ASSISTANT_2")
private val REFEREE_ROLE_LABELS = mapOf(
    "CENTRAL" to "Arbitro Central",
    "ASSISTANT_1" to "Asistente 1",
    "ASSISTANT_2" to "Asistente 2"
)

private data class RefereeSlot(
    val userId: String? = null,
    val name: String = "",
    val licenseNumber: String = "",
    val noLogin: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefereesDialog(
    match: Match,
    state: com.femexfut.android.ui.viewmodel.MatchRefereesUiState,
    onDismiss: () -> Unit,
    onSave: (List<MatchRefereeRequestDto>) -> Unit
) {
    // Hidratar slots desde state.referees una vez por matchId.
    var hydratedFor by remember { mutableStateOf<String?>(null) }
    var slots by remember { mutableStateOf<Map<String, RefereeSlot?>>(
        mapOf("CENTRAL" to null, "ASSISTANT_1" to null, "ASSISTANT_2" to null)
    ) }

    LaunchedEffect(state.matchId, state.isLoading, state.referees) {
        if (state.matchId == match.id && !state.isLoading && hydratedFor != match.id) {
            val next = mutableMapOf<String, RefereeSlot?>(
                "CENTRAL" to null, "ASSISTANT_1" to null, "ASSISTANT_2" to null
            )
            for (r in state.referees) {
                next[r.role] = RefereeSlot(
                    userId = r.userId,
                    name = r.name,
                    licenseNumber = r.licenseNumber.orEmpty(),
                    noLogin = r.userId == null
                )
            }
            slots = next
            hydratedFor = match.id
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Arbitros del partido")
                Text(
                    "${match.homeTeamName ?: match.homeTeamId.take(8)} vs ${match.awayTeamName ?: match.awayTeamId.take(8)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        },
        text = {
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    REFEREE_ROLE_KEYS.forEach { roleKey ->
                        RefereeSlotEditor(
                            roleLabel = REFEREE_ROLE_LABELS[roleKey] ?: roleKey,
                            slot = slots[roleKey],
                            arbitros = state.availableArbitros,
                            onChange = { newSlot -> slots = slots.toMutableMap().apply { put(roleKey, newSlot) } }
                        )
                    }
                    state.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !state.isSaving && !state.isLoading,
                onClick = {
                    val payload = mutableListOf<MatchRefereeRequestDto>()
                    REFEREE_ROLE_KEYS.forEach { roleKey ->
                        val slot = slots[roleKey] ?: return@forEach
                        if (slot.noLogin) {
                            val n = slot.name.trim()
                            if (n.isNotEmpty()) {
                                payload += MatchRefereeRequestDto(
                                    role = roleKey,
                                    userId = null,
                                    name = n,
                                    licenseNumber = slot.licenseNumber.trim().takeIf { it.isNotEmpty() }
                                )
                            }
                        } else {
                            slot.userId?.let { uid ->
                                payload += MatchRefereeRequestDto(
                                    role = roleKey, userId = uid, name = null, licenseNumber = null
                                )
                            }
                        }
                    }
                    onSave(payload)
                }
            ) { Text(if (state.isSaving) "Guardando..." else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefereeSlotEditor(
    roleLabel: String,
    slot: RefereeSlot?,
    arbitros: List<ManagedUserDto>,
    onChange: (RefereeSlot?) -> Unit
) {
    Surface(
        tonalElevation = 1.dp,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(roleLabel, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f))
                if (slot != null) {
                    TextButton(onClick = { onChange(null) }) {
                        Icon(Icons.Default.Clear, contentDescription = null,
                            modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Vaciar", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (slot == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onChange(RefereeSlot(noLogin = false)) },
                        enabled = arbitros.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null,
                            modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Registrado", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onChange(RefereeSlot(noLogin = true)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sin login", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (arbitros.isEmpty()) {
                    Text("No hay arbitros registrados.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            } else if (slot.noLogin) {
                OutlinedTextField(
                    value = slot.name,
                    onValueChange = { onChange(slot.copy(name = it)) },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = slot.licenseNumber,
                    onValueChange = { onChange(slot.copy(licenseNumber = it)) },
                    label = { Text("Licencia (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                var expanded by remember { mutableStateOf(false) }
                val selected = arbitros.firstOrNull { it.id == slot.userId }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = selected?.let { "${it.name}${it.licenseNumber?.let { l -> " — $l" } ?: ""}" }
                            ?: "Seleccioná un árbitro",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Árbitro") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        arbitros.forEach { u ->
                            DropdownMenuItem(
                                text = { Text("${u.name}${u.licenseNumber?.let { " — $it" } ?: ""}") },
                                onClick = {
                                    onChange(slot.copy(
                                        userId = u.id,
                                        name = u.name,
                                        licenseNumber = u.licenseNumber.orEmpty()
                                    ))
                                    expanded = false
                                }
                            )
                        }
                    }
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
    onCreate: (tournamentId: String, homeTeamId: String, awayTeamId: String, matchDate: String, matchday: Int, startersPerTeam: Int?, substitutions: String, periodMinutes: Int, substitutesCount: Int?, requiresBackupGoalkeeper: Boolean, minStaffCount: Int) -> Unit
) {
    var selectedTournament by remember { mutableStateOf(tournaments.firstOrNull()) }
    var selectedHomeTeam by remember { mutableStateOf<Team?>(null) }
    var selectedAwayTeam by remember { mutableStateOf<Team?>(null) }
    // Sólo equipos del torneo elegido. Un equipo pertenece a UN torneo.
    val teamsInTournament = teams.filter { it.tournamentId == selectedTournament?.id }
    // Fecha y hora separadas para que el usuario no tenga que escribir ISO-8601
    var dateText by remember { mutableStateOf("") }   // "2026-05-10"
    var timeText by remember { mutableStateOf("15:00") } // "15:00"
    var matchdayText by remember { mutableStateOf("") }

    // V3: 3 selectores de formato. Prefill desde el torneo seleccionado.
    var starters by remember { mutableStateOf<Int?>(selectedTournament?.startersPerTeam ?: 11) }
    var subs by remember { mutableStateOf(selectedTournament?.substitutions ?: "3") }
    var period by remember { mutableStateOf(selectedTournament?.periodMinutes ?: 45) }
    var substitutesCount by remember { mutableStateOf<Int?>(selectedTournament?.substitutesCount ?: 7) }
    var requiresBackupGk by remember { mutableStateOf(selectedTournament?.requiresBackupGoalkeeper ?: true) }
    var minStaff by remember { mutableStateOf(selectedTournament?.minStaffCount ?: 1) }

    // Cuando cambia el torneo, repoblar los selectores con sus defaults.
    LaunchedEffect(selectedTournament?.id) {
        selectedTournament?.let { t ->
            starters = t.startersPerTeam
            subs = t.substitutions
            period = t.periodMinutes
            substitutesCount = t.substitutesCount
            requiresBackupGk = t.requiresBackupGoalkeeper
            minStaff = t.minStaffCount
        }
    }

    var tournamentExpanded by remember { mutableStateOf(false) }
    var homeExpanded by remember { mutableStateOf(false) }
    var awayExpanded by remember { mutableStateOf(false) }

    val isValid = selectedTournament != null &&
            selectedHomeTeam != null &&
            selectedAwayTeam != null &&
            selectedHomeTeam?.id != selectedAwayTeam?.id &&
            dateText.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
            matchdayText.toIntOrNull() != null && (matchdayText.toIntOrNull() ?: 0) >= 1

    val scrollState = androidx.compose.foundation.rememberScrollState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Partido") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(scrollState)
            ) {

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
                                onClick = {
                                    selectedTournament = t
                                    // Reset equipos cuando cambia el torneo (los anteriores ya no aplican)
                                    selectedHomeTeam = null
                                    selectedAwayTeam = null
                                    tournamentExpanded = false
                                }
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
                        teamsInTournament.forEach { t ->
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
                        teamsInTournament.filter { it.id != selectedHomeTeam?.id }.forEach { t ->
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

                // Jornada (REQUERIDA — V3)
                OutlinedTextField(
                    value = matchdayText,
                    onValueChange = { if (it.all { c -> c.isDigit() }) matchdayText = it },
                    label = { Text("Jornada *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = matchdayText.isNotBlank() && matchdayText.toIntOrNull() == null
                )

                // V3: 3 selectores de formato (heredan del torneo, editables)
                MatchFormatSelectors(
                    starters = starters,
                    subs = subs,
                    period = period,
                    onStartersChange = { starters = it },
                    onSubsChange = { subs = it },
                    onPeriodChange = { period = it }
                )
                LineupFormatSelectors(
                    substitutesCount = substitutesCount,
                    requiresBackupGoalkeeper = requiresBackupGk,
                    minStaffCount = minStaff,
                    onSubstitutesChange = { substitutesCount = it },
                    onRequiresBackupGkChange = { requiresBackupGk = it },
                    onMinStaffChange = { minStaff = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = selectedTournament ?: return@Button
                    val home = selectedHomeTeam ?: return@Button
                    val away = selectedAwayTeam ?: return@Button
                    val md = matchdayText.toIntOrNull() ?: return@Button
                    // Armar ISO-8601: "2026-05-10T15:00:00Z"
                    val time = if (timeText.length == 5) "${timeText}:00" else timeText
                    val matchDate = "${dateText}T${time}Z"
                    onCreate(t.id, home.id, away.id, matchDate, md, starters, subs, period, substitutesCount, requiresBackupGk, minStaff)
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
    onSave: (matchDate: String, matchday: Int?, status: String, homeScore: Int, awayScore: Int, startersPerTeam: Int?, substitutions: String, periodMinutes: Int, substitutesCount: Int?, requiresBackupGoalkeeper: Boolean, minStaffCount: Int) -> Unit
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
    // V3: 3 selectores de formato, prefilled con los valores actuales del partido.
    var starters by remember { mutableStateOf(match.startersPerTeam) }
    var subs by remember { mutableStateOf(match.substitutions) }
    var period by remember { mutableStateOf(match.periodMinutes) }
    var substitutesCount by remember { mutableStateOf(match.substitutesCount) }
    var requiresBackupGk by remember { mutableStateOf(match.requiresBackupGoalkeeper) }
    var minStaff by remember { mutableStateOf(match.minStaffCount) }

    val statusOptions = listOf("SCHEDULED", "LIVE", "FINISHED", "POSTPONED", "CANCELLED")
    val statusLabels = mapOf(
        "SCHEDULED" to "Programado", "LIVE" to "En Vivo", "FINISHED" to "Finalizado",
        "POSTPONED" to "Pospuesto", "CANCELLED" to "Cancelado"
    )

    val isValid = dateText.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))

    val editScroll = androidx.compose.foundation.rememberScrollState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Partido") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(editScroll)
            ) {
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

                // V3: 3 selectores de formato (prefilled con los valores actuales)
                MatchFormatSelectors(
                    starters = starters,
                    subs = subs,
                    period = period,
                    onStartersChange = { starters = it },
                    onSubsChange = { subs = it },
                    onPeriodChange = { period = it }
                )
                LineupFormatSelectors(
                    substitutesCount = substitutesCount,
                    requiresBackupGoalkeeper = requiresBackupGk,
                    minStaffCount = minStaff,
                    onSubstitutesChange = { substitutesCount = it },
                    onRequiresBackupGkChange = { requiresBackupGk = it },
                    onMinStaffChange = { minStaff = it }
                )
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
                        awayScoreText.toIntOrNull() ?: 0,
                        starters,
                        subs,
                        period,
                        substitutesCount,
                        requiresBackupGk,
                        minStaff
                    )
                },
                enabled = isValid
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

private val MATCH_STATUS_VALUES = listOf("SCHEDULED", "LIVE", "FINISHED", "POSTPONED", "CANCELLED")
private val MATCH_STATUS_LABELS = mapOf(
    "SCHEDULED" to "Programado",
    "LIVE" to "En vivo",
    "FINISHED" to "Finalizado",
    "POSTPONED" to "Pospuesto",
    "CANCELLED" to "Cancelado"
)

/**
 * Filtros de la pantalla de Partidos: torneo / jornada / estado.
 * Las jornadas disponibles dependen del torneo seleccionado.
 * Todo client-side, sin pegarle al backend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchFilters(
    tournaments: List<Tournament>,
    availableMatchdays: List<Int>,
    filterTournamentId: String?,
    filterMatchday: Int?,
    filterStatus: String?,
    onTournamentChange: (String?) -> Unit,
    onMatchdayChange: (Int?) -> Unit,
    onStatusChange: (String?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tournaments.isNotEmpty()) {
            FilterDropdown(
                label = "Torneo",
                value = tournaments.firstOrNull { it.id == filterTournamentId }?.name ?: "Todos",
                options = listOf<Pair<String?, String>>(null to "Todos") +
                    tournaments.map { it.id to it.name },
                onSelect = { onTournamentChange(it) }
            )
        }
        if (availableMatchdays.isNotEmpty()) {
            FilterDropdown(
                label = "Jornada",
                value = filterMatchday?.let { "Jornada $it" } ?: "Todas",
                options = listOf<Pair<Int?, String>>(null to "Todas") +
                    availableMatchdays.map { it to "Jornada $it" },
                onSelect = { onMatchdayChange(it) }
            )
        }
        FilterDropdown(
            label = "Estado",
            value = filterStatus?.let { MATCH_STATUS_LABELS[it] ?: it } ?: "Todos",
            options = listOf<Pair<String?, String>>(null to "Todos") +
                MATCH_STATUS_VALUES.map { it to (MATCH_STATUS_LABELS[it] ?: it) },
            onSelect = { onStatusChange(it) }
        )
    }
}

/** Dropdown genérico para filtros. Cada opción es (valor, label). null = "Todos". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> FilterDropdown(
    label: String,
    value: String,
    options: List<Pair<T?, String>>,
    onSelect: (T?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (v, lbl) ->
                DropdownMenuItem(
                    text = { Text(lbl) },
                    onClick = {
                        onSelect(v)
                        expanded = false
                    }
                )
            }
        }
    }
}
