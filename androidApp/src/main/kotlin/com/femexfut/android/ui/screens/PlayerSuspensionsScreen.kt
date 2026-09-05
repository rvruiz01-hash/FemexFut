package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.PlayerSuspensionUiState
import com.femexfut.android.ui.viewmodel.PlayerSuspensionViewModel
import com.femexfut.domain.entities.DeactivationReason
import com.femexfut.domain.entities.PlayerSuspension

private val ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSuspensionsScreen(
    viewModel: PlayerSuspensionViewModel,
    userRole: String?
) {
    val state by viewModel.uiState.collectAsState()
    val isAdmin = userRole in ADMIN_ROLES

    var showCreate by remember { mutableStateOf(false) }
    var cancelTarget by remember { mutableStateOf<PlayerSuspension?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Sanciones") })
        },
        floatingActionButton = {
            if (isAdmin) {
                ExtendedFloatingActionButton(
                    onClick = { showCreate = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Nueva") }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {

            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = state.activeOnly,
                    onClick = { viewModel.setActiveOnly(!state.activeOnly) },
                    label = { Text("Solo activas") }
                )
                Spacer(Modifier.width(8.dp))
                Box {
                    var expanded by remember { mutableStateOf(false) }
                    val teamName = state.teams.firstOrNull { it.id == state.teamFilter }?.name ?: "Todos los equipos"
                    AssistChip(onClick = { expanded = true }, label = { Text(teamName) })
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(text = { Text("Todos los equipos") }, onClick = {
                            viewModel.setTeamFilter(null); expanded = false
                        })
                        state.teams.forEach { t ->
                            DropdownMenuItem(text = { Text(t.name) }, onClick = {
                                viewModel.setTeamFilter(t.id); expanded = false
                            })
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.error != null -> Text(state.error!!, color = MaterialTheme.colorScheme.error)
                state.suspensions.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("No hay sanciones", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.suspensions, key = { it.id }) { s ->
                        SuspensionCard(s = s, canCancel = isAdmin && s.isActive, onCancel = { cancelTarget = s })
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (showCreate) {
        CreateSuspensionDialog(
            state = state,
            onDismiss = { viewModel.clearFormError(); showCreate = false },
            onSave = { playerId, reason, startsAt, endsAt, matchesCount ->
                viewModel.create(playerId, reason, startsAt, endsAt, matchesCount) { showCreate = false }
            }
        )
    }

    cancelTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("¿Cancelar sanción?") },
            text = { Text("La sanción de ${target.playerName} se marcará como cancelada.") },
            confirmButton = {
                TextButton(onClick = { viewModel.cancel(target.id); cancelTarget = null }) {
                    Text("Cancelar sanción")
                }
            },
            dismissButton = { TextButton(onClick = { cancelTarget = null }) { Text("Volver") } }
        )
    }
}

@Composable
private fun SuspensionCard(s: PlayerSuspension, canCancel: Boolean, onCancel: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.playerName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                    Text(s.teamName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                StatusBadge(s)
                if (canCancel) {
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Delete, contentDescription = "Cancelar") }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Razón: ${s.reason}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(2.dp))
            Text("Desde: ${s.startsAt.take(10)}", style = MaterialTheme.typography.labelSmall)
            val modeText = when {
                s.matchesCount != null -> "${s.matchesRemaining ?: 0} / ${s.matchesCount} partidos restantes"
                s.endsAt != null -> "Hasta: ${s.endsAt!!.take(10)}"
                else -> "—"
            }
            Text(modeText, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StatusBadge(s: PlayerSuspension) {
    val (label, color) = when {
        s.isActive -> "Activa" to MaterialTheme.colorScheme.error
        s.deactivationReason == DeactivationReason.MATCHES_COMPLETED -> "Cumplida" to MaterialTheme.colorScheme.primary
        s.deactivationReason == DeactivationReason.EXPIRED -> "Expirada" to MaterialTheme.colorScheme.tertiary
        s.deactivationReason == DeactivationReason.CANCELLED -> "Cancelada" to MaterialTheme.colorScheme.outline
        else -> "Inactiva" to MaterialTheme.colorScheme.outline
    }
    Surface(color = color.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
        Text(label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateSuspensionDialog(
    state: PlayerSuspensionUiState,
    onDismiss: () -> Unit,
    onSave: (playerId: String, reason: String, startsAt: String, endsAt: String?, matchesCount: Int?) -> Unit
) {
    var playerId by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var startsAt by remember { mutableStateOf(currentIsoDate()) }
    var endsAt by remember { mutableStateOf("") }
    var matchesCount by remember { mutableStateOf("") }
    var byMatches by remember { mutableStateOf(false) }
    var playerMenuOpen by remember { mutableStateOf(false) }

    val playerLabel = state.players.firstOrNull { it.id == playerId }?.name ?: "Seleccionar jugador"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva sanción") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(onClick = { playerMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(playerLabel, maxLines = 1)
                    }
                    DropdownMenu(expanded = playerMenuOpen, onDismissRequest = { playerMenuOpen = false }) {
                        state.players.take(80).forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.name}${p.jerseyNumber?.let { " #$it" } ?: ""}") },
                                onClick = { playerId = p.id; playerMenuOpen = false }
                            )
                        }
                    }
                }
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Razón") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = startsAt, onValueChange = { startsAt = it }, label = { Text("Desde (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                Row {
                    FilterChip(selected = !byMatches, onClick = { byMatches = false }, label = { Text("Por fecha") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = byMatches, onClick = { byMatches = true }, label = { Text("Por partidos") })
                }
                if (byMatches) {
                    OutlinedTextField(value = matchesCount, onValueChange = { matchesCount = it.filter { c -> c.isDigit() } }, label = { Text("Cantidad de partidos") }, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedTextField(value = endsAt, onValueChange = { endsAt = it }, label = { Text("Hasta (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                }
                state.formError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = playerId.isNotBlank() && !state.saving,
                onClick = {
                    onSave(
                        playerId,
                        reason,
                        startsAt,
                        if (byMatches) null else endsAt.takeIf { it.isNotBlank() },
                        if (byMatches) matchesCount.toIntOrNull() else null
                    )
                }
            ) { Text(if (state.saving) "Guardando..." else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

private fun currentIsoDate(): String = java.time.LocalDate.now().toString()
