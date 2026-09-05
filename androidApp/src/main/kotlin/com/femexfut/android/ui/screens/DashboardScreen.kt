package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.DashboardViewModel
import com.femexfut.network.DashboardAlertDto
import com.femexfut.network.DashboardMatchSummaryDto
import com.femexfut.network.TopScorerDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(viewModel: DashboardViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val overview = uiState.overview

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier.fillMaxSize()
    ) {
        if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Text(
                        text = "Dashboard",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (uiState.error != null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "No se pudo cargar el dashboard",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    // Muestra el mensaje real del backend para debug.
                                    // Si el user no es admin verá "requires an L1-bound user".
                                    text = uiState.error ?: "",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                // Alerts
                overview?.alerts?.takeIf { it.isNotEmpty() }?.let { alerts ->
                    items(alerts) { alert ->
                        AlertCard(alert)
                    }
                }

                // Stat grid (2x2)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatCard(
                            title = "Equipos",
                            value = overview?.stats?.teams?.toString() ?: "—",
                            icon = Icons.Default.Shield,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            title = "Jugadores",
                            value = overview?.stats?.players?.toString() ?: "—",
                            icon = Icons.Default.Person,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatCard(
                            title = "Torneos",
                            value = overview?.stats?.tournaments?.toString() ?: "—",
                            icon = Icons.Default.EmojiEvents,
                            modifier = Modifier.weight(1f)
                        )
                        StatCard(
                            title = "Partidos",
                            value = overview?.stats?.matches?.toString() ?: "—",
                            icon = Icons.Default.SportsSoccer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Próximos partidos
                item {
                    SectionHeader("Próximos partidos", Icons.Default.CalendarToday)
                }
                val upcoming = overview?.upcomingMatches.orEmpty()
                if (upcoming.isEmpty()) {
                    item { EmptyHint("No hay partidos programados.") }
                } else {
                    items(upcoming) { match -> MatchSummaryCard(match, showScore = false) }
                }

                // Últimos resultados
                item {
                    SectionHeader("Últimos resultados", Icons.Default.CheckCircle)
                }
                val recents = overview?.recentResults.orEmpty()
                if (recents.isEmpty()) {
                    item { EmptyHint("Aún no hay resultados.") }
                } else {
                    items(recents) { match -> MatchSummaryCard(match, showScore = true) }
                }

                // Goleadores
                item {
                    SectionHeader("Goleadores", Icons.Default.SportsSoccer)
                }
                val scorers = overview?.topScorers.orEmpty()
                if (scorers.isEmpty()) {
                    item { EmptyHint("Sin goles registrados aún.") }
                } else {
                    itemsIndexed(scorers) { index, scorer ->
                        TopScorerRow(index, scorer)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    )
}

@Composable
private fun AlertCard(alert: DashboardAlertDto) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFFF8E1)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = Color(0xFFE08600)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = alert.message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF6E4A00),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MatchSummaryCard(match: DashboardMatchSummaryDto, showScore: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    match.tournamentName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Text(
                    formatDate(match.matchDate),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    match.homeTeamName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (showScore) "${match.homeScore} - ${match.awayScore}" else "— vs —",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                Text(
                    match.awayTeamName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            if (showScore) {
                Spacer(modifier = Modifier.height(4.dp))
                AssistChip(
                    onClick = {},
                    label = { Text("Finalizado", style = MaterialTheme.typography.labelSmall) },
                    enabled = false
                )
            }
        }
    }
}

@Composable
private fun TopScorerRow(index: Int, scorer: TopScorerDto) {
    val medal = when (index) {
        0 -> "🥇"
        1 -> "🥈"
        2 -> "🥉"
        else -> "${index + 1}."
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(medal, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(scorer.playerName, fontWeight = FontWeight.SemiBold)
                Text(
                    scorer.teamName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            Text(
                "${scorer.goals} ${if (scorer.goals == 1) "gol" else "goles"}",
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

private fun formatDate(iso: String): String {
    // Best-effort short formatter; backend returns ISO-8601 timestamps.
    return iso.substringBefore('T').let { date ->
        val time = iso.substringAfter('T', "").take(5)
        if (time.isNotEmpty()) "$date $time" else date
    }
}
