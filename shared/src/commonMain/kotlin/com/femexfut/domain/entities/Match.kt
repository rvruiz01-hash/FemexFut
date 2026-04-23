package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class Match(
    val id: String,
    val tenantId: String,
    val tournamentId: String,
    val homeTeamId: String,
    val awayTeamId: String,
    val refereeId: String? = null,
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
    // Resolved on the backend via JOIN — not stored locally in Phase 1.
    // Phase 2 will resolve these from the local Teams table.
    val homeTeamName: String? = null,
    val awayTeamName: String? = null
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
    val tenantId: String,
    val name: String,
    val address: String? = null,
    val capacity: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class Referee(
    val id: String,
    val tenantId: String,
    val name: String,
    val licenseNumber: String? = null,
    val photoUrl: String? = null,
    val isActive: Boolean = true
)
