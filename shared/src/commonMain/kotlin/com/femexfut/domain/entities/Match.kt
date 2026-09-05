package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class Match(
    val id: String,
    val ownerL1Id: String,
    val tournamentId: String,
    val homeTeamId: String,
    val awayTeamId: String,
    val venueId: String? = null,
    val matchDate: String,
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val status: MatchStatus = MatchStatus.SCHEDULED,
    val matchday: Int? = null,
    val notes: String? = null,
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false,
    // Resueltos en backend via JOIN — sólo lectura
    val homeTeamName: String? = null,
    val awayTeamName: String? = null,
    // IDs de los árbitros con login asignados al partido (pivote match_referees).
    // Se usa para que el árbitro decida si puede editar este partido.
    val refereeUserIds: List<String> = emptyList(),
    // V3: configuración de formato (heredada del torneo, override por partido).
    val startersPerTeam: Int? = null,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    // V4: lineup format defaults heredados del torneo, override por partido.
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

@Serializable
enum class MatchStatus {
    SCHEDULED, LIVE, FINISHED, POSTPONED, CANCELLED
}

@Serializable
data class MatchEvent(
    val id: String,
    val matchId: String,
    val type: EventType,
    val playerId: String? = null,
    val teamId: String,
    val minute: Int,
    val extraData: String = "{}",
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false
)

@Serializable
enum class EventType {
    GOAL, OWN_GOAL, PENALTY_SCORED, PENALTY_MISSED,
    YELLOW_CARD, RED_CARD, SECOND_YELLOW,
    SUBSTITUTION, INJURY
}

@Serializable
data class Venue(
    val id: String,
    val ownerL1Id: String,
    val name: String,
    val address: String? = null,
    val capacity: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)
