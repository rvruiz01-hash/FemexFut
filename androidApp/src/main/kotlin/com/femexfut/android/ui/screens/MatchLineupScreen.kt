package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.MatchLineupUiState
import com.femexfut.android.ui.viewmodel.MatchLineupViewModel
import com.femexfut.domain.entities.MatchLineupStatus
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.TeamStaff

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchLineupScreen(
    viewModel: MatchLineupViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(state.saveSuccess) {
        if (state.saveSuccess) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Alineación") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            state.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(state.error ?: "", color = MaterialTheme.colorScheme.error)
            }
            else -> LineupContent(state, viewModel, Modifier.padding(padding))
        }
    }
}

@Composable
private fun LineupContent(
    state: MatchLineupUiState,
    viewModel: MatchLineupViewModel,
    modifier: Modifier
) {
    val match = state.match ?: return
    val starterPlayers = state.players.filter { it.id in state.starterIds }
    val nonStarterPlayers = state.players.filter { it.id !in state.starterIds }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            LineupHeader(state)
        }

        item {
            SectionHeader(
                title = "Titulares",
                currentCount = state.starterIds.size,
                target = match.startersPerTeam,
                libre = match.startersPerTeam == null
            )
        }
        items(state.players, key = { "starter-${it.id}" }) { player ->
            val suspended = player.id in state.suspendedPlayerIds
            StarterRow(
                player = player,
                isSelected = state.starterIds.contains(player.id),
                isCaptain = state.captainPlayerId == player.id,
                isGoalkeeper = state.goalkeeperPlayerId == player.id ||
                    (state.starterIds.contains(player.id) && player.position == PlayerPosition.GK),
                suspended = suspended,
                suspensionMessage = state.suspensionMessageByPlayer[player.id],
                onToggle = { viewModel.toggleStarter(player.id) },
                onCaptain = { viewModel.setCaptain(player.id) },
                onGoalkeeper = { viewModel.setGoalkeeper(player.id) }
            )
        }

        item {
            Spacer(Modifier.height(8.dp))
            SectionHeader(
                title = "Suplentes",
                currentCount = state.substituteIds.size,
                target = match.substitutesCount,
                libre = match.substitutesCount == null
            )
        }
        items(nonStarterPlayers, key = { "sub-${it.id}" }) { player ->
            val suspended = player.id in state.suspendedPlayerIds
            SubstituteRow(
                player = player,
                isSelected = state.substituteIds.contains(player.id),
                isBackupGK = state.backupGoalkeeperId == player.id,
                showBackupGKToggle = match.requiresBackupGoalkeeper && state.substituteIds.contains(player.id),
                suspended = suspended,
                suspensionMessage = state.suspensionMessageByPlayer[player.id],
                onToggle = { viewModel.toggleSubstitute(player.id) },
                onBackupGK = { viewModel.toggleBackupGoalkeeper(player.id) }
            )
        }

        item {
            Spacer(Modifier.height(8.dp))
            SectionHeader(
                title = "Cuerpo Técnico",
                currentCount = state.selectedStaffIds.size,
                target = match.minStaffCount,
                libre = false,
                isMin = true
            )
        }
        if (state.teamStaff.isEmpty()) {
            item {
                Text(
                    "No hay cuerpo técnico cargado. Agregalos desde la pantalla del equipo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(state.teamStaff, key = { "staff-${it.id}" }) { staff ->
                StaffRow(
                    staff = staff,
                    isSelected = state.selectedStaffIds.contains(staff.id),
                    onToggle = { viewModel.toggleStaff(staff.id) }
                )
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            state.saveError?.let { err ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        err,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.saveDraft() },
                    enabled = !state.saving,
                    modifier = Modifier.weight(1f)
                ) { Text(if (state.saving) "Guardando..." else "Guardar borrador") }
                Button(
                    onClick = { viewModel.saveConfirmed() },
                    enabled = !state.saving,
                    modifier = Modifier.weight(1f)
                ) { Text(if (state.saving) "Guardando..." else "Confirmar") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun LineupHeader(state: MatchLineupUiState) {
    val match = state.match ?: return
    val team = state.team
    val opponent = state.opponent
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "${team?.name ?: "?"} vs ${opponent?.name ?: "?"}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                buildString {
                    append(match.matchDate.take(16).replace("T", " "))
                    match.matchday?.let { append(" · Jornada $it") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Titulares: ${match.startersPerTeam?.toString() ?: "Libre"} · " +
                    "Suplentes: ${match.substitutesCount?.toString() ?: "Libre"} · " +
                    "Mín. staff: ${match.minStaffCount}" +
                    if (match.requiresBackupGoalkeeper) " · Portero suplente requerido" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            state.lineup?.let { l ->
                Spacer(Modifier.height(4.dp))
                val statusLabel = when (l.status) {
                    MatchLineupStatus.DRAFT -> "Borrador"
                    MatchLineupStatus.CONFIRMED -> "Confirmada"
                }
                val statusColor = if (l.status == MatchLineupStatus.CONFIRMED)
                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                Surface(shape = MaterialTheme.shapes.small, color = statusColor.copy(alpha = 0.15f)) {
                    Text(
                        statusLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                l.lastModifiedBy?.let { uid ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Modificado por ${uid.take(8)}${l.lastModifiedAt?.let { " el ${it.take(16).replace("T", " ")}" } ?: ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    currentCount: Int,
    target: Int?,
    libre: Boolean,
    isMin: Boolean = false
) {
    val targetLabel = when {
        libre -> "$currentCount (libre)"
        target == null -> "$currentCount"
        isMin -> "$currentCount / mín. $target"
        else -> "$currentCount / $target"
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(targetLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
    }
}

@Composable
private fun StarterRow(
    player: Player,
    isSelected: Boolean,
    isCaptain: Boolean,
    isGoalkeeper: Boolean,
    suspended: Boolean = false,
    suspensionMessage: String? = null,
    onToggle: () -> Unit,
    onCaptain: () -> Unit,
    onGoalkeeper: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                suspended -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f)
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Checkbox queda deshabilitado cuando el jugador está suspendido.
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggle() },
                    enabled = !suspended
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${player.jerseyNumber?.let { "$it · " } ?: ""}${player.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (suspended) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        positionLabel(player.position),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (suspended) 0.3f else 0.6f)
                    )
                }
                if (suspended) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            "SUSPENDIDO",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (isSelected) {
                    IconButton(onClick = onCaptain, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = "Capitán",
                            tint = if (isCaptain) Color(0xFFFFB300) else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onGoalkeeper, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.SportsSoccer,
                            contentDescription = "Portero",
                            tint = if (isGoalkeeper) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (suspended && suspensionMessage != null) {
                Text(
                    suspensionMessage,
                    modifier = Modifier.padding(start = 48.dp, top = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun SubstituteRow(
    player: Player,
    isSelected: Boolean,
    isBackupGK: Boolean,
    showBackupGKToggle: Boolean,
    suspended: Boolean = false,
    suspensionMessage: String? = null,
    onToggle: () -> Unit,
    onBackupGK: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                suspended -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f)
                isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggle() },
                    enabled = !suspended
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${player.jerseyNumber?.let { "$it · " } ?: ""}${player.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (suspended) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        positionLabel(player.position),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (suspended) 0.3f else 0.6f)
                    )
                }
                if (suspended) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            "SUSPENDIDO",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (showBackupGKToggle) {
                    FilterChip(
                        selected = isBackupGK,
                        onClick = onBackupGK,
                        label = { Text("GK suplente", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            if (suspended && suspensionMessage != null) {
                Text(
                    suspensionMessage,
                    modifier = Modifier.padding(start = 48.dp, top = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun StaffRow(
    staff: TeamStaff,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = isSelected, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Text(staff.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    teamStaffRoleLabel(staff.role),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

private fun positionLabel(p: PlayerPosition): String = when (p) {
    PlayerPosition.GK -> "Portero"
    PlayerPosition.DEF -> "Defensa"
    PlayerPosition.MID -> "Mediocampista"
    PlayerPosition.FWD -> "Delantero"
}
