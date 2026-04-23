package com.femexfut.models

import kotlinx.serialization.Serializable

// ── Auth DTOs ──
@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class RegisterRequest(val email: String, val password: String, val name: String, val tenantId: String? = null, val role: String = "VIEWER")

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class AuthResponse(val accessToken: String, val refreshToken: String, val user: UserResponse)

@Serializable
data class UserResponse(val id: String, val email: String, val name: String, val role: String, val tenantId: String?, val avatarUrl: String?)

// ── Team DTOs ──
@Serializable
data class TeamRequest(val name: String, val shortName: String? = null, val logoUrl: String? = null, val colors: String? = "{}", val delegateId: String? = null)

@Serializable
data class TeamResponse(val id: String, val tenantId: String, val name: String, val shortName: String?, val logoUrl: String?, val colors: String, val delegateId: String?, val isActive: Boolean, val syncVersion: Long = 1)

// ── Player DTOs ──
@Serializable
data class PlayerRequest(val teamId: String, val name: String, val jerseyNumber: Int? = null, val position: String, val birthDate: String? = null, val photoUrl: String? = null, val curp: String? = null)

@Serializable
data class PlayerResponse(val id: String, val tenantId: String, val teamId: String, val name: String, val jerseyNumber: Int?, val position: String, val birthDate: String?, val photoUrl: String?, val curp: String?, val isActive: Boolean, val syncVersion: Long = 1)

// ── Tournament DTOs ──
@Serializable
data class TournamentRequest(val name: String, val format: String? = "LEAGUE", val seasonId: String? = null, val startDate: String? = null, val endDate: String? = null, val rules: String? = "{}")

@Serializable
data class TournamentResponse(val id: String, val tenantId: String, val name: String, val format: String, val status: String, val seasonId: String?, val startDate: String?, val endDate: String?, val rules: String, val syncVersion: Long = 1)

// ── Match DTOs ──
@Serializable
data class MatchRequest(val tournamentId: String, val homeTeamId: String, val awayTeamId: String, val refereeId: String? = null, val venueId: String? = null, val matchDate: String, val matchday: Int? = null, val notes: String? = null)

@Serializable
data class UpdateMatchRequest(
    val matchDate: String? = null,
    val matchday: Int? = null,
    val status: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null
)

@Serializable
data class MatchResponse(val id: String, val tenantId: String, val tournamentId: String, val homeTeamId: String, val awayTeamId: String, val refereeId: String?, val venueId: String?, val matchDate: String, val homeScore: Int, val awayScore: Int, val status: String, val matchday: Int?, val notes: String? = null, val syncVersion: Long = 1, val homeTeamName: String? = null, val awayTeamName: String? = null)

// ── Match Event DTOs ──
@Serializable
data class MatchEventRequest(val type: String, val playerId: String? = null, val teamId: String, val minute: Int, val extraData: String? = "{}")

@Serializable
data class MatchEventResponse(val id: String, val matchId: String, val type: String, val playerId: String?, val teamId: String, val minute: Int, val extraData: String)

// ── Sync DTOs ──
@Serializable
data class SyncPushRequest(val table: String, val operations: List<SyncOperation>)

@Serializable
data class SyncOperation(val type: String, val id: String, val data: String, val clientVersion: Long)

@Serializable
data class SyncPullResponse(val table: String, val changes: List<String>, val latestVersion: Long)

// ── Generic ──
@Serializable
data class ApiResponse<T>(val success: Boolean, val data: T? = null, val error: String? = null)

@Serializable
data class PaginatedResponse<T>(val data: List<T>, val total: Long, val page: Int, val pageSize: Int)
