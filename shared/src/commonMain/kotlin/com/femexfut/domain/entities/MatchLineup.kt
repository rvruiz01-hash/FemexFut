package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

/**
 * Alineación de un equipo en un partido. Una sola por (match, team).
 *
 * El DT del equipo (o el árbitro si el DT no llenó) la carga antes del
 * partido. Estado DRAFT vs CONFIRMED — sólo CONFIRMED dispara las
 * validaciones estrictas en backend.
 */
@Serializable
data class MatchLineup(
    val id: String,
    val matchId: String,
    val teamId: String,
    val status: MatchLineupStatus = MatchLineupStatus.DRAFT,
    val captainPlayerId: String? = null,
    val goalkeeperPlayerId: String? = null,  // sólo necesario si ningún titular es GK
    val players: List<LineupPlayerEntry> = emptyList(),
    val staff: List<LineupStaffEntry> = emptyList(),
    val submittedBy: String? = null,
    val submittedAt: String? = null,
    val lastModifiedBy: String? = null,
    val lastModifiedAt: String? = null,
    val syncVersion: Long = 1
)

@Serializable
enum class MatchLineupStatus { DRAFT, CONFIRMED }

@Serializable
data class LineupPlayerEntry(
    val playerId: String,
    val role: LineupPlayerRole,
    val isBackupGoalkeeper: Boolean = false
)

@Serializable
enum class LineupPlayerRole { STARTER, SUBSTITUTE }

@Serializable
data class LineupStaffEntry(
    val teamStaffId: String
)
