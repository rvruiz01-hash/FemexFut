package com.femexfut.models

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.date
import org.jetbrains.exposed.sql.javatime.timestampWithTimeZone

// NOTA: el modelo viejo tenía tabla `tenants`. Ahora el "tenant" es el ADMIN_L1 user
// y todas las entidades de negocio tienen `owner_l1_id UUID -> users(id)`.

object Users : Table("users") {
    val id = uuid("id").autoGenerate()
    val email = varchar("email", 255).uniqueIndex()
    val passwordHash = text("password_hash")
    val name = varchar("name", 200)
    val avatarUrl = text("avatar_url").nullable()
    val role = varchar("role", 20)
    // parent_user_id: quién creó este user (audit jerárquico)
    val parentUserId = uuid("parent_user_id").references(id).nullable()
    // owner_l1_id: FK al ADMIN_L1 dueño del tenant (NULL sólo para SUPER_ADMIN)
    val ownerL1Id = uuid("owner_l1_id").references(id).nullable()
    // branding de organización (sólo ADMIN_L1)
    val organizationName = varchar("organization_name", 200).nullable()
    val organizationSlug = varchar("organization_slug", 100).uniqueIndex().nullable()
    val organizationLogoUrl = text("organization_logo_url").nullable()
    val isActive = bool("is_active").default(true)
    val refreshToken = text("refresh_token").nullable()
    val refreshTokenExpiry = timestampWithTimeZone("refresh_token_expiry").nullable()
    val licenseNumber = varchar("license_number", 50).nullable()
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object Tournaments : Table("tournaments") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id) // FK al ADMIN_L1 (antes tenantId)
    val name = varchar("name", 200)
    val format = varchar("format", 20)
    val status = varchar("status", 20).default("DRAFT")
    val startDate = date("start_date").nullable()
    val endDate = date("end_date").nullable()
    val rules = jsonbText("rules").default("{}")
    // Defaults de formato heredados por los partidos del torneo (V3).
    val startersPerTeam = integer("starters_per_team").nullable()
    val substitutions = varchar("substitutions", 20).default("3")
    val periodMinutes = integer("period_minutes").default(45)
    // V4: lineup format defaults heredados por los partidos del torneo.
    val substitutesCount = integer("substitutes_count").nullable()
    val requiresBackupGoalkeeper = bool("requires_backup_goalkeeper").default(true)
    val minStaffCount = integer("min_staff_count").default(1)
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object Teams : Table("teams") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id) // antes tenantId
    // NUEVO: un team pertenece a UN SOLO torneo (regla de negocio)
    val tournamentId = uuid("tournament_id").references(Tournaments.id)
    val name = varchar("name", 200)
    val shortName = varchar("short_name", 10).nullable()
    val logoUrl = text("logo_url").nullable()
    val colors = jsonbText("colors").default("{}")
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object Players : Table("players") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id) // antes tenantId
    val teamId = uuid("team_id").references(Teams.id)
    val name = varchar("name", 200)
    val jerseyNumber = integer("jersey_number").nullable()
    val position = varchar("position", 10)
    val birthDate = date("birth_date").nullable()
    val photoUrl = text("photo_url").nullable()
    // curp NO es globalmente único (índice parcial en SQL, sin uniqueIndex en Exposed)
    val curp = varchar("curp", 18).nullable()
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object Venues : Table("venues") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id) // antes tenantId
    val name = varchar("name", 200)
    val address = text("address").nullable()
    val capacity = integer("capacity").nullable()
    val latitude = double("latitude").nullable()
    val longitude = double("longitude").nullable()
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object Matches : Table("matches") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id) // antes tenantId
    val tournamentId = uuid("tournament_id").references(Tournaments.id)
    val homeTeamId = uuid("home_team_id").references(Teams.id)
    val awayTeamId = uuid("away_team_id").references(Teams.id)
    // refereeId ELIMINADO — los árbitros viven en pivot match_referees
    val venueId = uuid("venue_id").references(Venues.id).nullable()
    val matchDate = timestampWithTimeZone("match_date")
    val matchday = integer("matchday").nullable()
    val status = varchar("status", 20).default("SCHEDULED")
    val homeScore = integer("home_score").default(0)
    val awayScore = integer("away_score").default(0)
    val notes = text("notes").nullable()
    // Override por partido. Heredados del torneo en POST y al generar fixtures (V3).
    val startersPerTeam = integer("starters_per_team").nullable()
    val substitutions = varchar("substitutions", 20).default("3")
    val periodMinutes = integer("period_minutes").default(45)
    // V4: lineup format overrides por partido (heredados del torneo en POST/generate).
    val substitutesCount = integer("substitutes_count").nullable()
    val requiresBackupGoalkeeper = bool("requires_backup_goalkeeper").default(true)
    val minStaffCount = integer("min_staff_count").default(1)
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object MatchEvents : Table("match_events") {
    val id = uuid("id").autoGenerate()
    val matchId = uuid("match_id").references(Matches.id)
    val type = varchar("type", 20)
    val playerId = uuid("player_id").references(Players.id).nullable()
    val teamId = uuid("team_id").references(Teams.id)
    val minute = integer("minute")
    // V6 — extensiones para la cédula arbitral:
    val half = integer("half").nullable()                                       // 1=1T 2=2T 3=ET1 4=ET2
    val extraPlayerId = uuid("extra_player_id").references(Players.id).nullable() // sólo SUBSTITUTION (entra)
    val reason = text("reason").nullable()                                       // motivo (tarjeta/lesión)
    val goalType = varchar("goal_type", 20).nullable()                           // NORMAL/PENALTY/OWN_GOAL
    val extraData = jsonbText("extra_data").default("{}")
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

// ── Pivots nuevos ──

object DtTeams : Table("dt_teams") {
    val id = uuid("id").autoGenerate()
    val userId = uuid("user_id").references(Users.id)
    val teamId = uuid("team_id").references(Teams.id)
    val assignedAt = timestampWithTimeZone("assigned_at")
    val assignedBy = uuid("assigned_by").references(Users.id).nullable()
    override val primaryKey = PrimaryKey(id)
}

object VisorTournaments : Table("visor_tournaments") {
    val id = uuid("id").autoGenerate()
    val userId = uuid("user_id").references(Users.id)
    val tournamentId = uuid("tournament_id").references(Tournaments.id)
    val assignedAt = timestampWithTimeZone("assigned_at")
    val assignedBy = uuid("assigned_by").references(Users.id).nullable()
    override val primaryKey = PrimaryKey(id)
}

object MatchReferees : Table("match_referees") {
    val id = uuid("id").autoGenerate()
    val matchId = uuid("match_id").references(Matches.id)
    val userId = uuid("user_id").references(Users.id).nullable()
    val name = varchar("name", 200).nullable()
    val role = varchar("role", 20) // CENTRAL | ASSISTANT_1 | ASSISTANT_2
    val licenseNumber = varchar("license_number", 50).nullable()
    val assignedAt = timestampWithTimeZone("assigned_at")
    val assignedBy = uuid("assigned_by").references(Users.id).nullable()
    override val primaryKey = PrimaryKey(id)
}

// ── V5: cuerpo técnico + alineaciones ──

object TeamStaff : Table("team_staff") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id)
    val teamId = uuid("team_id").references(Teams.id)
    val name = varchar("name", 200)
    val role = varchar("role", 30)
    val photoUrl = text("photo_url").nullable()
    val isActive = bool("is_active").default(true)
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object MatchLineups : Table("match_lineups") {
    val id = uuid("id").autoGenerate()
    val matchId = uuid("match_id").references(Matches.id)
    val teamId = uuid("team_id").references(Teams.id)
    val status = varchar("status", 20).default("DRAFT")
    val captainPlayerId = uuid("captain_player_id").references(Players.id).nullable()
    val goalkeeperPlayerId = uuid("goalkeeper_player_id").references(Players.id).nullable()
    val submittedBy = uuid("submitted_by").references(Users.id).nullable()
    val submittedAt = timestampWithTimeZone("submitted_at").nullable()
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val syncVersion = long("sync_version").default(1)
    override val primaryKey = PrimaryKey(id)
}

object MatchLineupPlayers : Table("match_lineup_players") {
    val id = uuid("id").autoGenerate()
    val matchLineupId = uuid("match_lineup_id").references(MatchLineups.id)
    val playerId = uuid("player_id").references(Players.id)
    val role = varchar("role", 20)
    val isBackupGoalkeeper = bool("is_backup_goalkeeper").default(false)
    val createdAt = timestampWithTimeZone("created_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    override val primaryKey = PrimaryKey(id)
}

object MatchLineupStaff : Table("match_lineup_staff") {
    val id = uuid("id").autoGenerate()
    val matchLineupId = uuid("match_lineup_id").references(MatchLineups.id)
    val teamStaffId = uuid("team_staff_id").references(TeamStaff.id)
    val createdAt = timestampWithTimeZone("created_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    override val primaryKey = PrimaryKey(id)
}

// ── V7: Suspensiones de jugadores (Fase D-3) ──

object PlayerSuspensions : Table("player_suspensions") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id)
    val playerId = uuid("player_id").references(Players.id)
    val reason = text("reason")
    val startsAt = date("starts_at")
    val endsAt = date("ends_at").nullable()
    val matchesCount = integer("matches_count").nullable()
    val matchesRemaining = integer("matches_remaining").nullable()
    val isActive = bool("is_active").default(true)
    val deactivatedAt = timestampWithTimeZone("deactivated_at").nullable()
    val deactivationReason = varchar("deactivation_reason", 30).nullable()
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    val isDeleted = bool("is_deleted").default(false)
    override val primaryKey = PrimaryKey(id)
}

object PlayerSuspensionMatches : Table("player_suspension_matches") {
    val id = uuid("id").autoGenerate()
    val suspensionId = uuid("suspension_id").references(PlayerSuspensions.id)
    val matchId = uuid("match_id").references(Matches.id)
    val appliedAt = timestampWithTimeZone("applied_at")
    override val primaryKey = PrimaryKey(id)
}

// ── V6: Cédula arbitral ──

object MatchRefereeSheets : Table("match_referee_sheets") {
    val id = uuid("id").autoGenerate()
    val matchId = uuid("match_id").references(Matches.id)
    val status = varchar("status", 20).default("PENDING")  // PENDING|IN_REVIEW|CLOSED|DEFAULT
    val defaultReason = text("default_reason").nullable()
    val summaryNotes = text("summary_notes").nullable()
    val pdfUrl = text("pdf_url").nullable()
    // Firmas (D-2)
    val signatureReferee = text("signature_referee").nullable()
    val signatureHomeCaptain = text("signature_home_captain").nullable()
    val signatureAwayCaptain = text("signature_away_captain").nullable()
    val captainHomePlayerId = uuid("captain_home_player_id").references(Players.id).nullable()
    val captainAwayPlayerId = uuid("captain_away_player_id").references(Players.id).nullable()
    // Audit cierre / mod admin
    val closedBy = uuid("closed_by").references(Users.id).nullable()
    val closedAt = timestampWithTimeZone("closed_at").nullable()
    val adminModifiedBy = uuid("admin_modified_by").references(Users.id).nullable()
    val adminModifiedAt = timestampWithTimeZone("admin_modified_at").nullable()
    // Audit estándar
    val createdAt = timestampWithTimeZone("created_at")
    val updatedAt = timestampWithTimeZone("updated_at")
    val createdBy = uuid("created_by").references(Users.id).nullable()
    val lastModifiedBy = uuid("last_modified_by").references(Users.id).nullable()
    val lastModifiedAt = timestampWithTimeZone("last_modified_at")
    val syncVersion = long("sync_version").default(1)
    override val primaryKey = PrimaryKey(id)
}

// ── V8: Email log (cédula arbitral, Fase D-5) ──

object EmailLog : Table("email_log") {
    val id = uuid("id").autoGenerate()
    val ownerL1Id = uuid("owner_l1_id").references(Users.id)
    val matchId = uuid("match_id").references(Matches.id).nullable()
    val sheetId = uuid("sheet_id").references(MatchRefereeSheets.id).nullable()
    val recipientEmail = varchar("recipient_email", 255)
    val recipientUserId = uuid("recipient_user_id").references(Users.id).nullable()
    val subject = text("subject")
    val bodySummary = text("body_summary").nullable()
    val triggerEvent = varchar("trigger_event", 40)
    val hasAttachment = bool("has_attachment").default(false)
    val attachmentSizeBytes = integer("attachment_size_bytes").nullable()
    val status = varchar("status", 20) // SENT|FAILED|MOCKED
    val errorMessage = text("error_message").nullable()
    val attemptedAt = timestampWithTimeZone("attempted_at")
    val sentAt = timestampWithTimeZone("sent_at").nullable()
    val createdBy = uuid("created_by").references(Users.id).nullable()
    override val primaryKey = PrimaryKey(id)
}
