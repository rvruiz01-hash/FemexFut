package com.femexfut.models

import kotlinx.serialization.Serializable

// ── Auth DTOs ──
@Serializable
data class LoginRequest(val email: String, val password: String)

// Roles válidos: SUPER_ADMIN, ADMIN_L1, ADMIN_L2, DT, ARBITRO, VISOR
@Serializable
data class RegisterRequest(val email: String, val password: String, val name: String, val ownerL1Id: String? = null, val role: String = "VISOR")

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class AuthResponse(val accessToken: String, val refreshToken: String, val user: UserResponse)

@Serializable
data class UserResponse(val id: String, val email: String, val name: String, val role: String, val ownerL1Id: String?, val avatarUrl: String?)

// ── Team DTOs ──
// dtUserId: usuario con role=DT asignado al equipo. NULL = "Sin DT".
// La asignación vive en la pivote `dt_teams`; el campo en TeamRequest es
// una conveniencia para que la UI mande/edite todo en un solo POST/PUT.
@Serializable
data class TeamRequest(
    val name: String,
    val tournamentId: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String? = "{}",
    val dtUserId: String? = null
)

@Serializable
data class ReplicateTeamRequest(val targetTournamentId: String)

@Serializable
data class TeamResponse(
    val id: String,
    val ownerL1Id: String,
    val tournamentId: String,
    val name: String,
    val shortName: String?,
    val logoUrl: String?,
    val colors: String,
    val syncVersion: Long = 1,
    val dtUserId: String? = null,
    val dtName: String? = null
)

// ── Player DTOs ──
@Serializable
data class PlayerRequest(val teamId: String, val name: String, val jerseyNumber: Int? = null, val position: String, val birthDate: String? = null, val photoUrl: String? = null, val curp: String? = null)

@Serializable
data class PlayerResponse(val id: String, val ownerL1Id: String, val teamId: String, val name: String, val jerseyNumber: Int?, val position: String, val birthDate: String?, val photoUrl: String?, val curp: String?, val syncVersion: Long = 1)

// ── Tournament DTOs ──
@Serializable
data class TournamentRequest(
    val name: String,
    val format: String? = "LEAGUE",
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String? = "{}",
    val startersPerTeam: Int? = 11,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    // V4: lineup format defaults heredados por los partidos del torneo.
    val substitutesCount: Int? = 7,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

@Serializable
data class TournamentResponse(
    val id: String, val ownerL1Id: String, val name: String, val format: String,
    val status: String, val startDate: String?, val endDate: String?, val rules: String,
    val syncVersion: Long = 1, val matchCount: Int = 0,
    val startersPerTeam: Int? = null,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

// ── Match DTOs ──
@Serializable
data class MatchRequest(
    val tournamentId: String, val homeTeamId: String, val awayTeamId: String,
    val venueId: String? = null,
    val matchDate: String,
    val matchday: Int,                            // V3: jornada ahora es REQUERIDA en POST
    val notes: String? = null,
    val startersPerTeam: Int? = null,             // null al crear → backend hereda del torneo
    val substitutions: String? = null,            // idem
    val periodMinutes: Int? = null,               // idem
    // V4: idem — null → heredados del torneo.
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean? = null,
    val minStaffCount: Int? = null
)

@Serializable
data class UpdateMatchRequest(
    val matchDate: String? = null,
    val matchday: Int? = null,
    val status: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val startersPerTeam: Int? = null,
    val substitutions: String? = null,
    val periodMinutes: Int? = null,
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean? = null,
    val minStaffCount: Int? = null
)

@Serializable
data class MatchResponse(
    val id: String, val ownerL1Id: String, val tournamentId: String,
    val homeTeamId: String, val awayTeamId: String, val venueId: String?,
    val matchDate: String, val homeScore: Int, val awayScore: Int, val status: String,
    val matchday: Int?, val notes: String? = null, val syncVersion: Long = 1,
    val homeTeamName: String? = null, val awayTeamName: String? = null,
    val refereeUserIds: List<String> = emptyList(),
    val startersPerTeam: Int? = null,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

// ── Match Event DTOs ──
@Serializable
data class MatchEventRequest(val type: String, val playerId: String? = null, val teamId: String, val minute: Int, val extraData: String? = "{}")

@Serializable
data class MatchEventResponse(val id: String, val matchId: String, val type: String, val playerId: String?, val teamId: String, val minute: Int, val extraData: String)

// ── Match Referees DTOs ──
// Hasta 3 árbitros por partido: CENTRAL + ASSISTANT_1 + ASSISTANT_2.
// Cada slot puede ser un user con role=ARBITRO O un nombre libre sin login.

@Serializable
data class MatchRefereeRequest(
    val role: String,                  // CENTRAL | ASSISTANT_1 | ASSISTANT_2
    val userId: String? = null,        // si es un ARBITRO registrado
    val name: String? = null,          // requerido si userId == null
    val licenseNumber: String? = null
)

@Serializable
data class MatchRefereeResponse(
    val id: String,
    val matchId: String,
    val role: String,
    val userId: String? = null,
    val name: String,                  // siempre poblado para display
    val licenseNumber: String? = null,
    val assignedAt: String,
    val assignedBy: String? = null
)

@Serializable
data class SetMatchRefereesRequest(
    val referees: List<MatchRefereeRequest>
)

// ── Sync DTOs ──
@Serializable
data class SyncPushRequest(val table: String, val operations: List<SyncOperation>)

@Serializable
data class SyncOperation(val type: String, val id: String, val data: String, val clientVersion: Long)

@Serializable
data class SyncPullResponse(val table: String, val changes: List<String>, val latestVersion: Long)

// ── Organization (ADMIN_L1) DTOs ──
// Una "organización" es un ADMIN_L1 user. El super admin las gestiona.

@Serializable
data class OrganizationRequest(
    val adminName: String,       // nombre del usuario L1 (ej: "Juan Pérez")
    val email: String,
    val password: String,        // el super admin lo define; el L1 lo podrá cambiar luego
    val organizationName: String,
    val organizationSlug: String,
    val organizationLogoUrl: String? = null,
    val acceptAutoSlug: Boolean = false  // si el slug está en uso y el cliente ya vio la sugerencia
)

@Serializable
data class OrganizationResponse(
    val id: String,
    val adminName: String,
    val email: String,
    val organizationName: String,
    val organizationSlug: String,
    val organizationLogoUrl: String?,
    val isActive: Boolean,
    val createdAt: String,
    val createdBy: String?
)

@Serializable
data class SlugCheckResponse(
    val available: Boolean,
    val suggestion: String  // si available=true, igual al pedido; si no, el próximo libre
)

// ── User Management DTOs ──

@Serializable
data class CreateUserRequest(
    val name: String,
    val email: String,
    val password: String,
    val role: String,                // ADMIN_L2, DT, ARBITRO, VISOR
    val licenseNumber: String? = null,        // sólo ARBITRO
    val tournamentIds: List<String> = emptyList()  // sólo VISOR (opcional)
)

@Serializable
data class UpdateUserRequest(
    val name: String,
    val email: String,
    val password: String? = null,    // sólo si quiere cambiarla
    val licenseNumber: String? = null
)

@Serializable
data class ManagedUserResponse(
    val id: String,
    val name: String,
    val email: String,
    val role: String,
    val isActive: Boolean,
    val licenseNumber: String? = null,
    val parentUserId: String? = null,
    val createdAt: String,
    val createdBy: String? = null,
    val tournamentIds: List<String> = emptyList()  // poblada para VISOR
)

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String
)

@Serializable
data class AssignVisorTournamentsRequest(
    val tournamentIds: List<String>
)

// ── Team Staff DTOs (V5) ──

@Serializable
data class TeamStaffRequest(
    val name: String,
    val role: String,        // valid: 'DIRECTOR_TECNICO' etc
    val photoUrl: String? = null
)

@Serializable
data class TeamStaffResponse(
    val id: String,
    val ownerL1Id: String,
    val teamId: String,
    val name: String,
    val role: String,
    val photoUrl: String?,
    val isActive: Boolean,
    val syncVersion: Long = 1
)

// ── Match Lineup DTOs (V5) ──

@Serializable
data class LineupPlayerEntry(
    val playerId: String,
    val role: String,                 // 'STARTER' | 'SUBSTITUTE'
    val isBackupGoalkeeper: Boolean = false
)

@Serializable
data class LineupStaffEntry(
    val teamStaffId: String
)

@Serializable
data class MatchLineupRequest(
    val status: String,               // 'DRAFT' | 'CONFIRMED'
    val captainPlayerId: String? = null,
    val goalkeeperPlayerId: String? = null,
    val players: List<LineupPlayerEntry>,
    val staff: List<LineupStaffEntry>
)

@Serializable
data class MatchLineupResponse(
    val id: String,
    val matchId: String,
    val teamId: String,
    val status: String,
    val captainPlayerId: String? = null,
    val goalkeeperPlayerId: String? = null,
    val players: List<LineupPlayerEntry> = emptyList(),
    val staff: List<LineupStaffEntry> = emptyList(),
    val submittedBy: String? = null,
    val submittedAt: String? = null,
    val lastModifiedBy: String? = null,
    val lastModifiedAt: String? = null,
    val syncVersion: Long = 1
)

// ── Referee Sheet (cédula arbitral — V6) DTOs ──

@Serializable
data class MatchEventRefereeRequest(
    val type: String,
    val teamId: String,
    val playerId: String? = null,
    val minute: Int,
    val half: Int? = null,
    val extraPlayerId: String? = null,
    val reason: String? = null,
    val goalType: String? = null,
    val extraData: String? = "{}"
)

@Serializable
data class MatchEventRefereeResponse(
    val id: String,
    val matchId: String,
    val type: String,
    val teamId: String,
    val playerId: String? = null,
    val minute: Int,
    val half: Int? = null,
    val extraPlayerId: String? = null,
    val reason: String? = null,
    val goalType: String? = null,
    val extraData: String = "{}",
    val createdBy: String? = null,
    val createdAt: String
)

@Serializable
data class RefereeSheetResponse(
    val id: String,
    val matchId: String,
    val status: String,
    val defaultReason: String? = null,
    val summaryNotes: String? = null,
    val pdfUrl: String? = null,
    val signatureReferee: String? = null,
    val signatureHomeCaptain: String? = null,
    val signatureAwayCaptain: String? = null,
    val captainHomePlayerId: String? = null,
    val captainAwayPlayerId: String? = null,
    val closedBy: String? = null,
    val closedAt: String? = null,
    val adminModifiedBy: String? = null,
    val adminModifiedAt: String? = null,
    val lastModifiedBy: String? = null,
    val lastModifiedAt: String? = null,
    val events: List<MatchEventRefereeResponse> = emptyList(),
    val syncVersion: Long = 1
)

@Serializable
data class UpdateRefereeSheetRequest(
    val summaryNotes: String? = null,
    val captainHomePlayerId: String? = null,
    val captainAwayPlayerId: String? = null
)

@Serializable
data class CloseRefereeSheetRequest(
    val summaryNotes: String? = null,
    val captainHomePlayerId: String? = null,
    val captainAwayPlayerId: String? = null,
    // D-2: firmas obligatorias al cerrar con status CLOSED.
    // Si vienen acá, se persisten en el mismo call. Si no, deben haberse
    // guardado previamente vía /signatures. Si al cerrar siguen faltando, 400.
    val signatureReferee: String? = null,
    val signatureHomeCaptain: String? = null,
    val signatureAwayCaptain: String? = null
)

@Serializable
data class DefaultRefereeSheetRequest(
    val defaultReason: String
)

@Serializable
data class SaveSignaturesRequest(
    val signatureReferee: String? = null,        // base64 PNG; null = no cambiar
    val signatureHomeCaptain: String? = null,
    val signatureAwayCaptain: String? = null
)

// ── Player Suspension DTOs (V7 / Fase D-3) ──

@Serializable
data class CreatePlayerSuspensionRequest(
    val playerId: String,
    val reason: String,
    val startsAt: String,                  // ISO date
    val endsAt: String? = null,            // null si modo por partidos
    val matchesCount: Int? = null          // null si modo por fecha
)

@Serializable
data class UpdatePlayerSuspensionRequest(
    val reason: String,
    val startsAt: String,
    val endsAt: String? = null,
    val matchesCount: Int? = null,
    val matchesRemaining: Int? = null      // L1 puede ajustar manualmente
)

@Serializable
data class PlayerSuspensionResponse(
    val id: String,
    val playerId: String,
    val playerName: String,
    val teamId: String,
    val teamName: String,
    val reason: String,
    val startsAt: String,
    val endsAt: String? = null,
    val matchesCount: Int? = null,
    val matchesRemaining: Int? = null,
    val isActive: Boolean,
    val deactivatedAt: String? = null,
    val deactivationReason: String? = null,
    val createdAt: String,
    val createdBy: String? = null,
    val syncVersion: Long = 1
)

// ── V8: Email log (Fase D-5) ──
@Serializable
data class EmailLogResponse(
    val id: String,
    val matchId: String? = null,
    val sheetId: String? = null,
    val recipientEmail: String,
    val recipientUserName: String? = null,
    val subject: String,
    val triggerEvent: String,
    val status: String,
    val errorMessage: String? = null,
    val hasAttachment: Boolean,
    val attachmentSizeBytes: Int? = null,
    val attemptedAt: String,
    val sentAt: String? = null
)

// ── Generic ──
@Serializable
data class ApiResponse<T>(val success: Boolean, val data: T? = null, val error: String? = null)

@Serializable
data class PaginatedResponse<T>(val data: List<T>, val total: Long, val page: Int, val pageSize: Int)
