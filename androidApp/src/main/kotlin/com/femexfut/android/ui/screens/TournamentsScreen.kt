package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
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

private val TOURNAMENT_ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TournamentsScreen(viewModel: TournamentsViewModel, userRole: String? = null) {
    val uiState by viewModel.uiState.collectAsState()
    val canMutate = userRole in TOURNAMENT_ADMIN_ROLES
    val snackbarHostState = remember { SnackbarHostState() }
    // V3: el botón "Generar Jornadas" abre este modal con los 3 selectores
    // requeridos. null = cerrado.
    var generateForTournament by remember { mutableStateOf<Tournament?>(null) }

    LaunchedEffect(uiState.fixturesGeneratedMessage) {
        uiState.fixturesGeneratedMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeFixturesMessage()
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
                    Icon(Icons.Default.Add, contentDescription = "Nuevo torneo")
                }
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
                            canMutate = canMutate,
                            isGenerating = uiState.generatingId == tournament.id,
                            onEdit = { viewModel.showEditDialog(tournament) },
                            onDelete = { viewModel.showDeleteConfirm(tournament.id) },
                            onGenerateFixtures = { generateForTournament = tournament }
                        )
                    }
                }
            }
        }

        if (uiState.showCreateDialog && canMutate) {
            CreateTournamentDialog(
                onDismiss = { viewModel.toggleCreateDialog() },
                onCreate = { name, format, starters, subs, period, substitutesCount, requiresBackupGk, minStaff ->
                    viewModel.createTournament(name, format, null, null, starters, subs, period, substitutesCount, requiresBackupGk, minStaff)
                }
            )
        }

        uiState.tournamentToEdit?.takeIf { canMutate }?.let { tournament ->
            EditTournamentDialog(
                tournament = tournament,
                onDismiss = { viewModel.closeEditDialog() },
                onSave = { name, format, starters, subs, period, substitutesCount, requiresBackupGk, minStaff ->
                    viewModel.submitEdit(name, format, starters, subs, period, substitutesCount, requiresBackupGk, minStaff)
                }
            )
        }

        if (uiState.deleteTargetId != null && canMutate) {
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

        generateForTournament?.takeIf { canMutate }?.let { tour ->
            GenerateFixturesDialog(
                tournament = tour,
                isLoading = uiState.generatingId == tour.id,
                onDismiss = { generateForTournament = null },
                onConfirm = { starters, subs, period, substitutesCount, requiresBackupGk, minStaff ->
                    viewModel.generateFixtures(tour.id, starters, subs, period, substitutesCount, requiresBackupGk, minStaff)
                    generateForTournament = null
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GenerateFixturesDialog(
    tournament: Tournament,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (starters: Int?, subs: String, period: Int, substitutesCount: Int?, requiresBackupGoalkeeper: Boolean, minStaffCount: Int) -> Unit
) {
    // Pre-llenar con lo que tenga el torneo; si vacío/inválido usar defaults sensatos.
    var starters by remember(tournament.id) { mutableStateOf<Int?>(tournament.startersPerTeam ?: 11) }
    var subs by remember(tournament.id) { mutableStateOf(tournament.substitutions.ifBlank { "3" }) }
    var period by remember(tournament.id) { mutableStateOf(if (tournament.periodMinutes in 15..45) tournament.periodMinutes else 45) }
    var substitutesCount by remember(tournament.id) { mutableStateOf(tournament.substitutesCount) }
    var requiresBackupGk by remember(tournament.id) { mutableStateOf(tournament.requiresBackupGoalkeeper) }
    var minStaff by remember(tournament.id) { mutableStateOf(tournament.minStaffCount) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Generar Jornadas") },
        text = {
            Column {
                Text(
                    "${tournament.name} — definí cómo se jugarán todos los partidos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(12.dp))
                MatchFormatSelectors(
                    starters = starters,
                    subs = subs,
                    period = period,
                    onStartersChange = { starters = it },
                    onSubsChange = { subs = it },
                    onPeriodChange = { period = it }
                )
                Spacer(modifier = Modifier.height(12.dp))
                LineupFormatSelectors(
                    substitutesCount = substitutesCount,
                    requiresBackupGoalkeeper = requiresBackupGk,
                    minStaffCount = minStaff,
                    onSubstitutesChange = { substitutesCount = it },
                    onRequiresBackupGkChange = { requiresBackupGk = it },
                    onMinStaffChange = { minStaff = it }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Estos valores se aplican a TODOS los partidos generados. Después podés editarlos uno por uno.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(starters, subs, period, substitutesCount, requiresBackupGk, minStaff) },
                enabled = !isLoading
            ) {
                Text(if (isLoading) "Generando..." else "Generar partidos")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isLoading) { Text("Cancelar") } }
    )
}

@Composable
fun TournamentCard(
    tournament: Tournament,
    canMutate: Boolean = true,
    isGenerating: Boolean = false,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
    onGenerateFixtures: () -> Unit = {}
) {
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
                    if (canMutate) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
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
            // Botón "Generar Jornadas" — visible si el torneo está en DRAFT o
            // si quedó en ACTIVE pero sin partidos (p.ej. el admin borró todos
            // los matches manualmente). Defensivo: el backend ya resetea a
            // DRAFT en el último delete, pero esto cubre datos legacy.
            val canGenerate = tournament.status == TournamentStatus.DRAFT ||
                (tournament.status == TournamentStatus.ACTIVE && tournament.matchCount == 0)
            if (canMutate && canGenerate) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onGenerateFixtures,
                    enabled = !isGenerating,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isGenerating) "Generando..." else "Generar Jornadas")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTournamentDialog(
    tournament: Tournament,
    onDismiss: () -> Unit,
    onSave: (String, TournamentFormat, Int?, String, Int, Int?, Boolean, Int) -> Unit
) {
    var name by remember { mutableStateOf(tournament.name) }
    var selectedFormat by remember { mutableStateOf(tournament.format) }
    var starters by remember { mutableStateOf(tournament.startersPerTeam) }
    var subs by remember { mutableStateOf(tournament.substitutions) }
    var period by remember { mutableStateOf(tournament.periodMinutes) }
    var substitutesCount by remember { mutableStateOf(tournament.substitutesCount) }
    var requiresBackupGk by remember { mutableStateOf(tournament.requiresBackupGoalkeeper) }
    var minStaff by remember { mutableStateOf(tournament.minStaffCount) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar Torneo") },
        text = {
            androidx.compose.foundation.rememberScrollState().let { scrollState ->
                Column(modifier = Modifier.verticalScroll(scrollState)) {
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
                    Spacer(modifier = Modifier.height(16.dp))
                    MatchFormatSelectors(
                        starters = starters,
                        subs = subs,
                        period = period,
                        onStartersChange = { starters = it },
                        onSubsChange = { subs = it },
                        onPeriodChange = { period = it }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    LineupFormatSelectors(
                        substitutesCount = substitutesCount,
                        requiresBackupGoalkeeper = requiresBackupGk,
                        minStaffCount = minStaff,
                        onSubstitutesChange = { substitutesCount = it },
                        onRequiresBackupGkChange = { requiresBackupGk = it },
                        onMinStaffChange = { minStaff = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim(), selectedFormat, starters, subs, period, substitutesCount, requiresBackupGk, minStaff) },
                enabled = name.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateTournamentDialog(
    onDismiss: () -> Unit,
    onCreate: (String, TournamentFormat, Int?, String, Int, Int?, Boolean, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf(TournamentFormat.LEAGUE) }
    var starters by remember { mutableStateOf<Int?>(11) }
    var subs by remember { mutableStateOf("3") }
    var period by remember { mutableStateOf(45) }
    var substitutesCount by remember { mutableStateOf<Int?>(7) }
    var requiresBackupGk by remember { mutableStateOf(true) }
    var minStaff by remember { mutableStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Torneo") },
        text = {
            androidx.compose.foundation.rememberScrollState().let { scrollState ->
                Column(modifier = Modifier.verticalScroll(scrollState)) {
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
                    Spacer(modifier = Modifier.height(16.dp))
                    MatchFormatSelectors(
                        starters = starters,
                        subs = subs,
                        period = period,
                        onStartersChange = { starters = it },
                        onSubsChange = { subs = it },
                        onPeriodChange = { period = it }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    LineupFormatSelectors(
                        substitutesCount = substitutesCount,
                        requiresBackupGoalkeeper = requiresBackupGk,
                        minStaffCount = minStaff,
                        onSubstitutesChange = { substitutesCount = it },
                        onRequiresBackupGkChange = { requiresBackupGk = it },
                        onMinStaffChange = { minStaff = it }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onCreate(name, selectedFormat, starters, subs, period, substitutesCount, requiresBackupGk, minStaff) },
                enabled = name.isNotBlank()
            ) {
                Text("Crear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

// ─────────────────────────────────────────────────────────────
// V3: Selectores compartidos de formato de partido (titulares, sustituciones, duración)
// Reutilizados desde TournamentsScreen y MatchesScreen.
// ─────────────────────────────────────────────────────────────

internal val SUBSTITUTION_OPTIONS: List<Pair<String, String>> = listOf(
    "1" to "1",
    "2" to "2",
    "3" to "3",
    "MORE_THAN_3" to "Más de 3 (sin reingreso)",
    "UNLIMITED" to "Libre (con reingreso)"
)

internal fun startersLabel(value: Int?): String = when (value) {
    null -> "Libre"
    else -> "$value vs $value"
}

internal fun subsLabel(value: String): String =
    SUBSTITUTION_OPTIONS.firstOrNull { it.first == value }?.second ?: value

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MatchFormatSelectors(
    starters: Int?,
    subs: String,
    period: Int,
    onStartersChange: (Int?) -> Unit,
    onSubsChange: (String) -> Unit,
    onPeriodChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DropdownSelector(
            label = "Titulares por equipo",
            value = startersLabel(starters),
            options = listOf<Int?>(5, 6, 7, 8, 9, 10, 11, null),
            optionLabel = { startersLabel(it) },
            onSelect = onStartersChange
        )
        DropdownSelector(
            label = "Sustituciones",
            value = subsLabel(subs),
            options = SUBSTITUTION_OPTIONS.map { it.first },
            optionLabel = { subsLabel(it) },
            onSelect = onSubsChange
        )
        DropdownSelector(
            label = "Duración por tiempo (min)",
            value = "$period min",
            options = (15..45).toList(),
            optionLabel = { "$it min" },
            onSelect = onPeriodChange
        )
    }
}

internal fun substitutesLabel(value: Int?): String = when (value) {
    null -> "Libre"
    else -> "$value"
}

/**
 * V4: selectores adicionales para reglas de alineación.
 * Suplentes (0..15 + Libre/null), portero suplente obligatorio (Switch),
 * mínimo de cuerpo técnico (0..10).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LineupFormatSelectors(
    substitutesCount: Int?,
    requiresBackupGoalkeeper: Boolean,
    minStaffCount: Int,
    onSubstitutesChange: (Int?) -> Unit,
    onRequiresBackupGkChange: (Boolean) -> Unit,
    onMinStaffChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DropdownSelector(
            label = "Suplentes en alineación",
            value = substitutesLabel(substitutesCount),
            options = (0..15).toList<Int>().map { it as Int? } + listOf<Int?>(null),
            optionLabel = { substitutesLabel(it) },
            onSelect = onSubstitutesChange
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Portero suplente obligatorio", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Exigir al menos 1 portero entre los suplentes.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Switch(checked = requiresBackupGoalkeeper, onCheckedChange = onRequiresBackupGkChange)
        }
        DropdownSelector(
            label = "Mínimo cuerpo técnico",
            value = "$minStaffCount",
            options = (0..10).toList(),
            optionLabel = { "$it" },
            onSelect = onMinStaffChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> DropdownSelector(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(optionLabel(opt)) },
                    onClick = { onSelect(opt); expanded = false }
                )
            }
        }
    }
}
