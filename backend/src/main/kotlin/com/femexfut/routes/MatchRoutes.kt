package com.femexfut.routes

import com.femexfut.config.NotFoundException
import com.femexfut.middleware.*
import com.femexfut.models.*
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

fun Route.matchRoutes() {
    authenticate("auth-jwt") {
        route("/matches") {
            get {
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val role = call.getUserRole()
                val tournamentId = call.request.queryParameters["tournamentId"]?.let { UUID.fromString(it) }
                val matchday = call.request.queryParameters["matchday"]?.toIntOrNull()

                val HomeTeams = Teams.alias("home_teams")
                val AwayTeams = Teams.alias("away_teams")

                val matches = transaction {
                    val query = Matches
                        .join(HomeTeams, JoinType.LEFT, Matches.homeTeamId, HomeTeams[Teams.id])
                        .join(AwayTeams, JoinType.LEFT, Matches.awayTeamId, AwayTeams[Teams.id])
                        .selectAll()
                        .where { (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) }
                    tournamentId?.let { query.andWhere { Matches.tournamentId eq it } }
                    matchday?.let { query.andWhere { Matches.matchday eq it } }
                    when (role) {
                        // DT ve sólo partidos donde juega alguno de sus equipos.
                        "DT" -> query.andWhere {
                            val dtTeamIds = DtTeams.select(DtTeams.teamId).where { DtTeams.userId eq userId }
                            (Matches.homeTeamId inSubQuery dtTeamIds) or (Matches.awayTeamId inSubQuery dtTeamIds)
                        }
                        // VISOR ve sólo partidos de torneos asignados.
                        "VISOR" -> query.andWhere {
                            Matches.tournamentId inSubQuery (
                                VisorTournaments.select(VisorTournaments.tournamentId)
                                    .where { VisorTournaments.userId eq userId }
                            )
                        }
                    }
                    val rows = query.orderBy(Matches.matchDate).map { it.toMatchResponse(HomeTeams, AwayTeams) }
                    // Batch: traer asignaciones de árbitros para todos los partidos
                    // visibles, agruparlas por matchId, y mergear refereeUserIds.
                    if (rows.isEmpty()) rows
                    else {
                        val matchIds = rows.map { UUID.fromString(it.id) }
                        val refsByMatch = MatchReferees
                            .selectAll()
                            .where {
                                (MatchReferees.matchId inList matchIds) and
                                (MatchReferees.userId.isNotNull())
                            }
                            .groupBy({ it[MatchReferees.matchId].toString() }) {
                                it[MatchReferees.userId].toString()
                            }
                        rows.map { it.copy(refereeUserIds = refsByMatch[it.id] ?: emptyList()) }
                    }
                }
                call.respond(ApiResponse(success = true, data = matches))
            }

            // GET /matches/{id} — detalle de un partido (con nombres de equipos
            // via leftJoin). Necesario para la pantalla de carga de alineación.
            // Cualquiera con visibilidad al match puede leerlo: el filter por
            // ownerL1Id ya garantiza scope. Para DT/VISOR se podría tightenear
            // pero el flujo de alineación lo usa el DT del equipo o el árbitro
            // asignado — ambos roles con acceso legítimo al match.
            get("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing match ID"))

                val HomeTeams = Teams.alias("home_teams")
                val AwayTeams = Teams.alias("away_teams")

                val match = transaction {
                    Matches
                        .join(HomeTeams, JoinType.LEFT, Matches.homeTeamId, HomeTeams[Teams.id])
                        .join(AwayTeams, JoinType.LEFT, Matches.awayTeamId, AwayTeams[Teams.id])
                        .selectAll()
                        .where {
                            (Matches.id eq matchId) and
                            (Matches.ownerL1Id eq ownerL1Id) and
                            (Matches.isDeleted eq false)
                        }
                        .firstOrNull()
                        ?.toMatchResponse(HomeTeams, AwayTeams)
                        ?: throw NotFoundException("Match not found")
                }
                call.respond(ApiResponse(success = true, data = match))
            }

            post {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val request = call.receive<MatchRequest>()
                val now = OffsetDateTime.now()

                val HomeTeams = Teams.alias("home_teams")
                val AwayTeams = Teams.alias("away_teams")

                val match = transaction {
                    // V3: heredar formato del torneo si la request no override.
                    val tourRow = Tournaments.selectAll()
                        .where { Tournaments.id eq UUID.fromString(request.tournamentId) }
                        .firstOrNull()
                        ?: throw IllegalArgumentException("Tournament not found")
                    val inheritedStarters = request.startersPerTeam ?: tourRow[Tournaments.startersPerTeam]
                    val inheritedSubs = request.substitutions ?: tourRow[Tournaments.substitutions]
                    val inheritedPeriod = request.periodMinutes ?: tourRow[Tournaments.periodMinutes]
                    // V4: lineup format defaults heredados del torneo si no override.
                    val inheritedSubsCount = request.substitutesCount ?: tourRow[Tournaments.substitutesCount]
                    val inheritedReqBackupGk = request.requiresBackupGoalkeeper ?: tourRow[Tournaments.requiresBackupGoalkeeper]
                    val inheritedMinStaff = request.minStaffCount ?: tourRow[Tournaments.minStaffCount]

                    val matchId = Matches.insert {
                        it[Matches.ownerL1Id] = ownerL1Id
                        it[tournamentId] = UUID.fromString(request.tournamentId)
                        it[homeTeamId] = UUID.fromString(request.homeTeamId)
                        it[awayTeamId] = UUID.fromString(request.awayTeamId)
                        // refereeId ya no existe en matches; se maneja en pivote match_referees (FASE-2)
                        it[venueId] = request.venueId?.let { v -> UUID.fromString(v) }
                        it[matchDate] = parseMatchDate(request.matchDate)
                        it[matchday] = request.matchday
                        it[startersPerTeam] = inheritedStarters
                        it[substitutions] = inheritedSubs
                        it[periodMinutes] = inheritedPeriod
                        it[substitutesCount] = inheritedSubsCount
                        it[requiresBackupGoalkeeper] = inheritedReqBackupGk
                        it[minStaffCount] = inheritedMinStaff
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[createdBy] = userId
                        it[lastModifiedBy] = userId
                    } get Matches.id

                    // V6: nace cédula arbitral PENDING automáticamente.
                    MatchRefereeSheets.insert {
                        it[MatchRefereeSheets.matchId] = matchId
                        it[status] = "PENDING"
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[createdBy] = userId
                        it[lastModifiedBy] = userId
                    }

                    Matches
                        .join(HomeTeams, JoinType.LEFT, Matches.homeTeamId, HomeTeams[Teams.id])
                        .join(AwayTeams, JoinType.LEFT, Matches.awayTeamId, AwayTeams[Teams.id])
                        .selectAll()
                        .where { Matches.id eq matchId }
                        .first()
                        .toMatchResponse(HomeTeams, AwayTeams)
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = match))
            }

            put("/{id}") {
                val matchId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing match ID"))
                // Permite editar a full admin O al árbitro asignado al partido
                call.requireArbitroOrFullAdmin(matchId)
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val request = call.receive<UpdateMatchRequest>()
                val now = OffsetDateTime.now()

                val HomeTeams = Teams.alias("home_teams")
                val AwayTeams = Teams.alias("away_teams")

                val match = transaction {
                    val existing = Matches.selectAll()
                        .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) }
                        .firstOrNull() ?: throw NotFoundException("Match not found")
                    val newVersion = existing[Matches.syncVersion] + 1L

                    Matches.update({ (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) }) {
                        request.matchDate?.let { d -> it[matchDate] = parseMatchDate(d) }
                        request.matchday?.let { d -> it[matchday] = d }
                        request.status?.let { s -> it[status] = s }
                        request.homeScore?.let { s -> it[homeScore] = s }
                        request.awayScore?.let { s -> it[awayScore] = s }
                        // V3: patch semantics — sólo aplican si vienen no-null.
                        request.startersPerTeam?.let { v -> it[startersPerTeam] = v }
                        request.substitutions?.let { v -> it[substitutions] = v }
                        request.periodMinutes?.let { v -> it[periodMinutes] = v }
                        // V4: patch semantics — sólo aplican si vienen no-null.
                        request.substitutesCount?.let { v -> it[substitutesCount] = v }
                        request.requiresBackupGoalkeeper?.let { v -> it[requiresBackupGoalkeeper] = v }
                        request.minStaffCount?.let { v -> it[minStaffCount] = v }
                        it[syncVersion] = newVersion
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                    }

                    Matches
                        .join(HomeTeams, JoinType.LEFT, Matches.homeTeamId, HomeTeams[Teams.id])
                        .join(AwayTeams, JoinType.LEFT, Matches.awayTeamId, AwayTeams[Teams.id])
                        .selectAll()
                        .where { Matches.id eq matchId }
                        .first()
                        .toMatchResponse(HomeTeams, AwayTeams)
                }
                call.respond(ApiResponse(success = true, data = match))
            }

            delete("/{id}") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing match ID"))
                val now = OffsetDateTime.now()
                transaction {
                    // Necesitamos saber el torneo para resetear su status si
                    // queda sin partidos.
                    val tourId = Matches.selectAll()
                        .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) }
                        .firstOrNull()?.get(Matches.tournamentId)
                        ?: throw NotFoundException("Match not found")

                    val updated = Matches.update({ (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Match not found")

                    // Si el torneo quedó SIN partidos vivos, lo regresamos a
                    // DRAFT — eso re-habilita el botón "Generar Jornadas" en
                    // la UI. Solo resetea si actualmente está ACTIVE; un
                    // torneo FINISHED/CANCELLED queda como está.
                    val remaining = Matches.selectAll().where {
                        (Matches.tournamentId eq tourId) and (Matches.isDeleted eq false)
                    }.count()
                    if (remaining == 0L) {
                        Tournaments.update({
                            (Tournaments.id eq tourId) and (Tournaments.status eq "ACTIVE")
                        }) {
                            it[status] = "DRAFT"
                            it[updatedAt] = now
                            it[lastModifiedAt] = now
                        }
                    }
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }

            post("/{id}/events") {
                val matchId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing match ID"))
                // Eventos: full admin O árbitro asignado al partido
                call.requireArbitroOrFullAdmin(matchId)
                val userId = call.getUserId()
                val request = call.receive<MatchEventRequest>()
                val now = OffsetDateTime.now()

                val event = transaction {
                    // Verify match exists
                    Matches.selectAll().where { Matches.id eq matchId }.firstOrNull()
                        ?: throw NotFoundException("Match not found")

                    val eventId = MatchEvents.insert {
                        it[MatchEvents.matchId] = matchId
                        it[type] = request.type
                        it[playerId] = request.playerId?.let { p -> UUID.fromString(p) }
                        it[teamId] = UUID.fromString(request.teamId)
                        it[minute] = request.minute
                        it[extraData] = request.extraData ?: "{}"
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[createdBy] = userId
                        it[lastModifiedBy] = userId
                    } get MatchEvents.id

                    // Update match score if goal
                    if (request.type in listOf("GOAL", "PENALTY_SCORED")) {
                        val match = Matches.selectAll().where { Matches.id eq matchId }.first()
                        val teamUUID = UUID.fromString(request.teamId)
                        if (teamUUID == match[Matches.homeTeamId]) {
                            Matches.update({ Matches.id eq matchId }) {
                                it[homeScore] = match[homeScore] + 1
                                it[updatedAt] = now
                            }
                        } else {
                            Matches.update({ Matches.id eq matchId }) {
                                it[awayScore] = match[awayScore] + 1
                                it[updatedAt] = now
                            }
                        }
                    }

                    MatchEvents.selectAll().where { MatchEvents.id eq eventId }.first().toMatchEventResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = event))
            }
        }
    }
}

/**
 * Normalizes a date string to OffsetDateTime.
 */
private fun parseMatchDate(raw: String): OffsetDateTime {
    val normalized = raw.trim()
        .replace(" ", "T")
        .let { if (!it.contains("+") && !it.endsWith("Z")) "${it}Z" else it }
        .let { if (it.length == 11) "${it.dropLast(1)}T00:00:00Z" else it } // date-only
    return OffsetDateTime.parse(normalized)
}

private fun ResultRow.toMatchResponse(
    homeAlias: Alias<Teams>,
    awayAlias: Alias<Teams>
) = MatchResponse(
    id = this[Matches.id].toString(),
    ownerL1Id = this[Matches.ownerL1Id].toString(),
    tournamentId = this[Matches.tournamentId].toString(),
    homeTeamId = this[Matches.homeTeamId].toString(),
    awayTeamId = this[Matches.awayTeamId].toString(),
    venueId = this[Matches.venueId]?.toString(),
    matchDate = this[Matches.matchDate].toString(),
    homeScore = this[Matches.homeScore],
    awayScore = this[Matches.awayScore],
    status = this[Matches.status],
    matchday = this[Matches.matchday],
    syncVersion = this[Matches.syncVersion],
    homeTeamName = this.getOrNull(homeAlias[Teams.name]),
    awayTeamName = this.getOrNull(awayAlias[Teams.name]),
    startersPerTeam = this[Matches.startersPerTeam],
    substitutions = this[Matches.substitutions],
    periodMinutes = this[Matches.periodMinutes],
    substitutesCount = this[Matches.substitutesCount],
    requiresBackupGoalkeeper = this[Matches.requiresBackupGoalkeeper],
    minStaffCount = this[Matches.minStaffCount]
)

private fun ResultRow.toMatchEventResponse() = MatchEventResponse(
    id = this[MatchEvents.id].toString(),
    matchId = this[MatchEvents.matchId].toString(),
    type = this[MatchEvents.type],
    playerId = this[MatchEvents.playerId]?.toString(),
    teamId = this[MatchEvents.teamId].toString(),
    minute = this[MatchEvents.minute],
    extraData = this[MatchEvents.extraData]
)
