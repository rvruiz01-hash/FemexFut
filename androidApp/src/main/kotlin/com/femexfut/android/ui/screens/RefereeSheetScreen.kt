package com.femexfut.android.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Download
import androidx.compose.ui.platform.LocalContext
import com.femexfut.android.ui.components.SignaturePad
import com.femexfut.android.ui.components.decodeSignatureBitmap
import com.femexfut.android.ui.components.rememberSignaturePadState
import com.femexfut.android.ui.viewmodel.RefereeSheetUiState
import com.femexfut.android.ui.viewmodel.RefereeSheetViewModel
import com.femexfut.android.ui.viewmodel.canEditSheet
import com.femexfut.android.ui.viewmodel.canReopenSheet
import com.femexfut.android.util.PdfDownloader
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.RefereeEvent
import com.femexfut.domain.entities.RefereeSheetStatus
import com.femexfut.network.ApiClient
import com.femexfut.network.RefereeEventRequestDto
import com.femexfut.network.TokenProvider
import org.koin.compose.koinInject

private val EVENT_TYPES = listOf(
    "GOAL" to "Gol",
    "YELLOW_CARD" to "Tarjeta amarilla",
    "RED_CARD" to "Tarjeta roja",
    "SECOND_YELLOW" to "Doble amarilla",
    "SUBSTITUTION" to "Cambio",
    "INJURY" to "Lesión"
)
private val GOAL_TYPES = listOf("NORMAL" to "Normal", "PENALTY" to "De penal", "OWN_GOAL" to "Autogol")
private val HALF_OPTIONS = listOf(1 to "1T", 2 to "2T", 3 to "ET1", 4 to "ET2")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefereeSheetScreen(
    viewModel: RefereeSheetViewModel,
    userRole: String?,
    currentUserId: String?,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.actionError) {
        state.actionError?.let {
            snackbar.showSnackbar(it)
            viewModel.clearActionError()
        }
    }

    val isAssignedReferee = state.match?.refereeUserIds?.contains(currentUserId ?: "") == true
    val editable = canEditSheet(state.sheet?.status, userRole, isAssignedReferee)
    val reopenable = canReopenSheet(userRole)

    var tab by remember { mutableStateOf(0) }
    var editingEvent by remember { mutableStateOf<RefereeEvent?>(null) }
    var showAddEvent by remember { mutableStateOf(false) }
    var showCloseDialog by remember { mutableStateOf(false) }
    var showDefaultDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Cédula arbitral") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        floatingActionButton = {
            if (tab == 0 && editable) {
                FloatingActionButton(onClick = { showAddEvent = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Agregar evento")
                }
            }
        }
    ) { padding ->
        when {
            state.isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.error != null -> Box(Modifier.fillMaxSize().padding(padding).padding(16.dp), contentAlignment = Alignment.Center) {
                Text(state.error ?: "", color = MaterialTheme.colorScheme.error)
            }
            else -> Column(Modifier.fillMaxSize().padding(padding)) {
                SheetHeader(state)
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Eventos") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Resumen") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Firmas") })
                    Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Acciones") })
                }
                when (tab) {
                    0 -> EventsTab(
                        state = state,
                        editable = editable,
                        onEdit = { editingEvent = it },
                        onDelete = { viewModel.deleteEvent(it) }
                    )
                    1 -> SummaryTab(state, editable, viewModel)
                    2 -> SignaturesTab(
                        state = state,
                        editable = editable,
                        viewModel = viewModel,
                        userRole = userRole
                    )
                    3 -> ActionsTab(
                        state = state,
                        editable = editable,
                        reopenable = reopenable,
                        onClose = { showCloseDialog = true },
                        onDefault = { showDefaultDialog = true },
                        onReopen = { viewModel.reopen() },
                        onGotoSignatures = { tab = 2 }
                    )
                }
            }
        }
    }

    if (showAddEvent) {
        EventDialog(
            initial = null,
            state = state,
            onDismiss = { showAddEvent = false },
            onConfirm = { req ->
                viewModel.addEvent(req)
                showAddEvent = false
            }
        )
    }
    editingEvent?.let { ev ->
        EventDialog(
            initial = ev,
            state = state,
            onDismiss = { editingEvent = null },
            onConfirm = { req ->
                viewModel.updateEvent(ev.id, req)
                editingEvent = null
            }
        )
    }
    if (showCloseDialog) {
        CloseSheetDialog(
            state = state,
            onDismiss = { showCloseDialog = false },
            onConfirm = { notes, ch, ca ->
                viewModel.close(notes, ch, ca)
                showCloseDialog = false
            }
        )
    }
    if (showDefaultDialog) {
        DefaultSheetDialog(
            onDismiss = { showDefaultDialog = false },
            onConfirm = { reason ->
                viewModel.markDefault(reason)
                showDefaultDialog = false
            }
        )
    }
}

@Composable
private fun SheetHeader(state: RefereeSheetUiState) {
    val match = state.match ?: return
    val sheet = state.sheet
    val statusLabel = when (sheet?.status) {
        RefereeSheetStatus.PENDING -> "Pendiente"
        RefereeSheetStatus.IN_REVIEW -> "En revisión"
        RefereeSheetStatus.CLOSED -> "Cerrada"
        RefereeSheetStatus.DEFAULT -> "DEFAULT"
        else -> "-"
    }
    val statusColor = when (sheet?.status) {
        RefereeSheetStatus.CLOSED -> MaterialTheme.colorScheme.primary
        RefereeSheetStatus.DEFAULT -> MaterialTheme.colorScheme.error
        RefereeSheetStatus.IN_REVIEW -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(modifier = Modifier.fillMaxWidth(), tonalElevation = 1.dp) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "${state.homeTeam?.name ?: match.homeTeamId.take(8)} vs ${state.awayTeam?.name ?: match.awayTeamId.take(8)}",
                fontWeight = FontWeight.Bold
            )
            Text(
                buildString {
                    append(match.matchDate.take(16).replace("T", " "))
                    match.matchday?.let { append(" · Jornada $it") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(4.dp))
            Surface(shape = MaterialTheme.shapes.small, color = statusColor.copy(alpha = 0.15f)) {
                Text(
                    statusLabel,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    color = statusColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            sheet?.lastModifiedAt?.let {
                Spacer(Modifier.height(2.dp))
                Text("Última modificación: ${it.take(16).replace("T", " ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun EventsTab(
    state: RefereeSheetUiState,
    editable: Boolean,
    onEdit: (RefereeEvent) -> Unit,
    onDelete: (RefereeEvent) -> Unit
) {
    val events = state.sheet?.events.orEmpty().sortedBy { it.minute }
    if (events.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Sin eventos cargados", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
        }
        return
    }
    val playersById = (state.homePlayers + state.awayPlayers).associateBy { it.id }
    val teamNameById = mapOf(
        state.match?.homeTeamId.orEmpty() to (state.homeTeam?.name ?: "Local"),
        state.match?.awayTeamId.orEmpty() to (state.awayTeam?.name ?: "Visitante")
    )
    Column(
        Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        events.forEach { ev ->
            EventRow(ev, playersById, teamNameById, editable, onEdit, onDelete)
        }
    }
}

@Composable
private fun EventRow(
    ev: RefereeEvent,
    playersById: Map<String, Player>,
    teamNameById: Map<String, String>,
    editable: Boolean,
    onEdit: (RefereeEvent) -> Unit,
    onDelete: (RefereeEvent) -> Unit
) {
    val playerName = ev.playerId?.let { playersById[it]?.name } ?: "-"
    val extraName = ev.extraPlayerId?.let { playersById[it]?.name }
    val teamName = teamNameById[ev.teamId] ?: ev.teamId.take(8)
    val typeLabel = EVENT_TYPES.firstOrNull { it.first == ev.type }?.second ?: ev.type
    val halfLabel = ev.half?.let { HALF_OPTIONS.firstOrNull { h -> h.first == it }?.second } ?: ""
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("$typeLabel — $teamName", fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium)
                Text(
                    buildString {
                        append("Min ${ev.minute}")
                        if (halfLabel.isNotEmpty()) append(" · $halfLabel")
                        append(" · $playerName")
                        if (ev.type == "SUBSTITUTION" && extraName != null) append(" → $extraName")
                        ev.goalType?.let { gt ->
                            val g = GOAL_TYPES.firstOrNull { it.first == gt }?.second ?: gt
                            append(" · $g")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                ev.reason?.takeIf { it.isNotBlank() }?.let {
                    Text("Motivo: $it", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
            if (editable) {
                IconButton(onClick = { onEdit(ev) }) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar",
                        modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onDelete(ev) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar",
                        tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SummaryTab(state: RefereeSheetUiState, editable: Boolean, viewModel: RefereeSheetViewModel) {
    val sheet = state.sheet ?: return
    var notes by remember(sheet.id, sheet.syncVersion) { mutableStateOf(sheet.summaryNotes.orEmpty()) }
    var capHome by remember(sheet.id, sheet.syncVersion) { mutableStateOf(sheet.captainHomePlayerId) }
    var capAway by remember(sheet.id, sheet.syncVersion) { mutableStateOf(sheet.captainAwayPlayerId) }

    Column(
        Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Observación general del árbitro", style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
            enabled = editable,
            placeholder = { Text("Notas, incidentes, advertencias...") },
            minLines = 4
        )
        PlayerPicker(
            label = "Capitán Local",
            players = state.homePlayers,
            selectedId = capHome,
            enabled = editable,
            onSelect = { capHome = it }
        )
        PlayerPicker(
            label = "Capitán Visitante",
            players = state.awayPlayers,
            selectedId = capAway,
            enabled = editable,
            onSelect = { capAway = it }
        )
        sheet.defaultReason?.takeIf { it.isNotBlank() }?.let { reason ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                Column(Modifier.padding(10.dp)) {
                    Text("Motivo DEFAULT", fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelMedium)
                    Text(reason, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (editable) {
            Button(
                onClick = { viewModel.saveSummary(notes.ifBlank { null }, capHome, capAway) },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.saving) "Guardando..." else "Guardar resumen") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerPicker(
    label: String,
    players: List<Player>,
    selectedId: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = players.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = it }) {
        OutlinedTextField(
            value = selected?.name ?: "(sin asignar)",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            enabled = enabled,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("(sin asignar)") }, onClick = { onSelect(null); expanded = false })
            players.forEach { p ->
                DropdownMenuItem(
                    text = { Text("${p.jerseyNumber?.let { "#$it · " } ?: ""}${p.name}") },
                    onClick = { onSelect(p.id); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun ActionsTab(
    state: RefereeSheetUiState,
    editable: Boolean,
    reopenable: Boolean,
    onClose: () -> Unit,
    onDefault: () -> Unit,
    onReopen: () -> Unit,
    onGotoSignatures: () -> Unit
) {
    val status = state.sheet?.status
    val sheet = state.sheet
    val missing = buildList {
        if (sheet?.signatureReferee.isNullOrBlank()) add("árbitro central")
        if (sheet?.signatureHomeCaptain.isNullOrBlank()) add("capitán local")
        if (sheet?.signatureAwayCaptain.isNullOrBlank()) add("capitán visitante")
    }
    val canClose = missing.isEmpty()
    val context = LocalContext.current
    val apiClient: ApiClient = koinInject()
    val tokenProvider: TokenProvider = koinInject()
    val canDownload = (status == RefereeSheetStatus.CLOSED || status == RefereeSheetStatus.DEFAULT) &&
        !sheet?.pdfUrl.isNullOrBlank()
    val matchId = state.match?.id
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canDownload && matchId != null) {
            Button(
                onClick = {
                    val token = tokenProvider.getAccessToken().orEmpty()
                    val url = "${apiClient.getBaseUrl()}/matches/$matchId/referee-sheet/pdf"
                    PdfDownloader.downloadAndNotify(
                        context,
                        url,
                        token,
                        "cedula-${matchId.take(8)}.pdf"
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Download, contentDescription = null,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Descargar PDF")
            }
        }
        if (editable && (status == RefereeSheetStatus.PENDING || status == RefereeSheetStatus.IN_REVIEW)) {
            if (!canClose) {
                Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Faltan firmas para cerrar:", fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelMedium)
                        Text(missing.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onGotoSignatures) { Text("Ir a Firmas") }
                    }
                }
            }
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving && canClose) {
                Text("Cerrar cédula")
            }
            OutlinedButton(onClick = onDefault, modifier = Modifier.fillMaxWidth(), enabled = !state.saving) {
                Text("Marcar DEFAULT (no se jugó)")
            }
        }
        if (reopenable && (status == RefereeSheetStatus.CLOSED || status == RefereeSheetStatus.DEFAULT)) {
            Button(
                onClick = onReopen,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.saving,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
            ) { Text("Reabrir cédula") }
            Text(
                "Al reabrir, la cédula vuelve a estado IN_REVIEW. Quedará registrado quién y cuándo.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        if (!editable && !reopenable) {
            Text("Sin acciones disponibles para tu rol.",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
    }
}

// ── Dialogs ──

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventDialog(
    initial: RefereeEvent?,
    state: RefereeSheetUiState,
    onDismiss: () -> Unit,
    onConfirm: (RefereeEventRequestDto) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: "GOAL") }
    var teamId by remember { mutableStateOf(initial?.teamId ?: state.match?.homeTeamId ?: "") }
    var playerId by remember { mutableStateOf(initial?.playerId) }
    var extraPlayerId by remember { mutableStateOf(initial?.extraPlayerId) }
    var minute by remember { mutableStateOf(initial?.minute?.toString() ?: "") }
    var half by remember { mutableStateOf(initial?.half ?: 1) }
    var reason by remember { mutableStateOf(initial?.reason.orEmpty()) }
    var goalType by remember { mutableStateOf(initial?.goalType ?: "NORMAL") }

    val teamPlayers = when (teamId) {
        state.match?.homeTeamId -> state.homePlayers
        state.match?.awayTeamId -> state.awayPlayers
        else -> emptyList()
    }
    val canSave = minute.toIntOrNull() != null && teamId.isNotBlank() &&
        (type == "SUBSTITUTION" || playerId != null) &&
        (type != "SUBSTITUTION" || (playerId != null && extraPlayerId != null))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Agregar evento" else "Editar evento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())) {
                Dropdown(label = "Tipo", value = EVENT_TYPES.firstOrNull { it.first == type }?.second ?: type,
                    options = EVENT_TYPES) { type = it }
                Dropdown(label = "Equipo",
                    value = when (teamId) {
                        state.match?.homeTeamId -> state.homeTeam?.name ?: "Local"
                        state.match?.awayTeamId -> state.awayTeam?.name ?: "Visitante"
                        else -> "-"
                    },
                    options = listOfNotNull(
                        state.match?.homeTeamId?.let { it to (state.homeTeam?.name ?: "Local") },
                        state.match?.awayTeamId?.let { it to (state.awayTeam?.name ?: "Visitante") }
                    )) { teamId = it; playerId = null; extraPlayerId = null }
                Dropdown(
                    label = if (type == "SUBSTITUTION") "Jugador que sale" else "Jugador",
                    value = teamPlayers.firstOrNull { it.id == playerId }?.name ?: "(elegir)",
                    options = teamPlayers.map { it.id to "${it.jerseyNumber?.let { n -> "#$n " } ?: ""}${it.name}" }
                ) { playerId = it }
                if (type == "SUBSTITUTION") {
                    Dropdown(
                        label = "Jugador que entra",
                        value = teamPlayers.firstOrNull { it.id == extraPlayerId }?.name ?: "(elegir)",
                        options = teamPlayers.filter { it.id != playerId }
                            .map { it.id to "${it.jerseyNumber?.let { n -> "#$n " } ?: ""}${it.name}" }
                    ) { extraPlayerId = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minute, onValueChange = { if (it.all { c -> c.isDigit() } && it.length <= 3) minute = it },
                        label = { Text("Minuto") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                    Dropdown(label = "Período",
                        value = HALF_OPTIONS.firstOrNull { it.first == half }?.second ?: "1T",
                        options = HALF_OPTIONS.map { it.first to it.second },
                        modifier = Modifier.weight(1f)
                    ) { half = it }
                }
                if (type == "GOAL") {
                    Dropdown(label = "Tipo de gol",
                        value = GOAL_TYPES.firstOrNull { it.first == goalType }?.second ?: "Normal",
                        options = GOAL_TYPES) { goalType = it }
                }
                if (type == "YELLOW_CARD" || type == "RED_CARD" || type == "INJURY") {
                    OutlinedTextField(
                        value = reason, onValueChange = { reason = it },
                        label = { Text("Motivo (opcional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    onConfirm(RefereeEventRequestDto(
                        type = type, teamId = teamId, playerId = playerId,
                        minute = minute.toIntOrNull() ?: 0,
                        half = half,
                        extraPlayerId = if (type == "SUBSTITUTION") extraPlayerId else null,
                        reason = reason.ifBlank { null },
                        goalType = if (type == "GOAL") goalType else null
                    ))
                }
            ) { Text(if (initial == null) "Agregar" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Dropdown(
    label: String,
    value: String,
    options: List<Pair<T, String>>,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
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
                DropdownMenuItem(text = { Text(lbl) }, onClick = { onSelect(v); expanded = false })
            }
        }
    }
}

@Composable
private fun CloseSheetDialog(
    state: RefereeSheetUiState,
    onDismiss: () -> Unit,
    onConfirm: (String?, String?, String?) -> Unit
) {
    var notes by remember { mutableStateOf(state.sheet?.summaryNotes.orEmpty()) }
    var capHome by remember { mutableStateOf(state.sheet?.captainHomePlayerId) }
    var capAway by remember { mutableStateOf(state.sheet?.captainAwayPlayerId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cerrar cédula") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Al cerrar, la cédula no podrá editarse salvo por un administrador.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                OutlinedTextField(
                    value = notes, onValueChange = { notes = it },
                    label = { Text("Observación general (opcional)") },
                    modifier = Modifier.fillMaxWidth(), minLines = 3
                )
                PlayerPicker("Capitán Local", state.homePlayers, capHome, enabled = true) { capHome = it }
                PlayerPicker("Capitán Visitante", state.awayPlayers, capAway, enabled = true) { capAway = it }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(notes.ifBlank { null }, capHome, capAway) }) { Text("Cerrar cédula") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun SignaturesTab(
    state: RefereeSheetUiState,
    editable: Boolean,
    viewModel: RefereeSheetViewModel,
    userRole: String?
) {
    val sheet = state.sheet ?: return
    val isAdmin = userRole == "ADMIN_L1" || userRole == "ADMIN_L2" || userRole == "SUPER_ADMIN"
    // CLOSED/DEFAULT: solo admin modifica
    val sigEditable = editable && (sheet.status == RefereeSheetStatus.PENDING ||
        sheet.status == RefereeSheetStatus.IN_REVIEW || isAdmin)

    var capHome by remember(sheet.id, sheet.syncVersion) { mutableStateOf(sheet.captainHomePlayerId) }
    var capAway by remember(sheet.id, sheet.syncVersion) { mutableStateOf(sheet.captainAwayPlayerId) }
    val captainsDirty = capHome != sheet.captainHomePlayerId || capAway != sheet.captainAwayPlayerId

    Column(
        Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Cada firma se dibuja con el dedo. Para los capitanes, primero elegí el jugador, después firmá y guardá. Se requieren las 3 firmas para CERRAR la cédula.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )

        SignaturePanel(
            title = "Firma del Árbitro Central",
            existing = sheet.signatureReferee,
            editable = sigEditable,
            saving = state.saving,
            onSave = { b64 -> viewModel.saveSignatures(signatureReferee = b64) }
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Capitán Local", fontWeight = FontWeight.SemiBold)
            PlayerPicker(
                label = "Capitán Local",
                players = state.homePlayers,
                selectedId = capHome,
                enabled = sigEditable,
                onSelect = { capHome = it }
            )
            SignaturePanel(
                title = "",
                existing = sheet.signatureHomeCaptain,
                editable = sigEditable && !capHome.isNullOrBlank(),
                saving = state.saving,
                disabledReason = if (capHome.isNullOrBlank()) "Elegí el capitán antes de firmar" else null,
                onSave = { b64 -> viewModel.saveSignatures(signatureHomeCaptain = b64) }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Capitán Visitante", fontWeight = FontWeight.SemiBold)
            PlayerPicker(
                label = "Capitán Visitante",
                players = state.awayPlayers,
                selectedId = capAway,
                enabled = sigEditable,
                onSelect = { capAway = it }
            )
            SignaturePanel(
                title = "",
                existing = sheet.signatureAwayCaptain,
                editable = sigEditable && !capAway.isNullOrBlank(),
                saving = state.saving,
                disabledReason = if (capAway.isNullOrBlank()) "Elegí el capitán antes de firmar" else null,
                onSave = { b64 -> viewModel.saveSignatures(signatureAwayCaptain = b64) }
            )
        }

        if (sigEditable && captainsDirty) {
            Button(
                onClick = { viewModel.saveSummary(null, capHome, capAway) },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.saving) "Guardando..." else "Guardar capitanes") }
        }
    }
}

@Composable
private fun SignaturePanel(
    title: String,
    existing: String?,
    editable: Boolean,
    saving: Boolean,
    disabledReason: String? = null,
    onSave: (String) -> Unit
) {
    var replacing by remember(existing) { mutableStateOf(false) }
    val padState = rememberSignaturePadState()
    val showCanvas = existing.isNullOrBlank() || replacing

    Surface(
        tonalElevation = 1.dp,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (title.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (!existing.isNullOrBlank()) {
                        Icon(Icons.Default.Check, contentDescription = "Firmada",
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            if (!showCanvas && !existing.isNullOrBlank()) {
                val bmp = remember(existing) { decodeSignatureBitmap(existing) }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Firma guardada",
                        modifier = Modifier.fillMaxWidth().height(120.dp)
                            .background(androidx.compose.ui.graphics.Color.White)
                    )
                } else {
                    Text("(Firma guardada — no se pudo previsualizar)",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (editable) {
                    TextButton(onClick = { replacing = true }) { Text("Reemplazar firma") }
                }
            }
            if (showCanvas) {
                SignaturePad(
                    state = padState,
                    enabled = editable,
                    modifier = Modifier.fillMaxWidth().height(150.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { padState.clear() }, enabled = editable) {
                        Text("Limpiar")
                    }
                    Button(
                        onClick = {
                            padState.capture()?.let {
                                onSave(it)
                                padState.clear()
                                replacing = false
                            }
                        },
                        enabled = editable && !saving && padState.hasContent
                    ) { Text("Guardar firma") }
                    if (!existing.isNullOrBlank() && replacing) {
                        TextButton(onClick = { replacing = false; padState.clear() }) { Text("Cancelar") }
                    }
                }
                disabledReason?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun DefaultSheetDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Marcar DEFAULT") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Usar cuando el partido no se jugó. Indicá el motivo.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = reason, onValueChange = { reason = it },
                    label = { Text("Motivo *") }, modifier = Modifier.fillMaxWidth(), minLines = 3
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(reason) }, enabled = reason.isNotBlank()) {
                Text("Marcar DEFAULT")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
