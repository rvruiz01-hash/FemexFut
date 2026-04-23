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
                val tenantId = call.getTenantId()
                val tournamentId = call.request.queryParameters["tournamentId"]?.let { UUID.fromString(it) }
                val matchday = call.request.queryParameters["matchday"]?.toIntOrNull()

                val HomeTeams = Teams.alias("home_teams")
                val AwayTeams = Teams.alias("away_teams")

                val matches = transaction {
                    val query = Matches
                        .join(HomeTeams, JoinType.LEFT, Matches.homeTeamId, HomeTeams[Teams.id])
                        .join(AwayTeams, JoinType.LEFT, Matches.awayTeamId, AwayTeams[Teams.id])
                        .selectAll()
                        .where { (Matches.tenantId eq tenantId) and (Matches.isDeleted eq false) }
                    tournamentId?.let { query.andWhere { Matches.tournamentId eq it } }
                    matchday?.let { query.andWhere { Matches.matchday eq it } }
                    query.orderBy(Matches.matchDate).map { it.toMatchResponse(HomeTeams, AwayTeams) }
                }
                call.respond(ApiResponse(success = true, data = matches))
            }

            post {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val request = call.receive<MatchRequest>()
                val now = OffsetDateTime.now()

                val HomeTeams = Teams.alias("home_teams")
                val AwayTeams = Teams.alias("away_teams")

                val match = transaction {
                    val matchId = Matches.insert {
                        it[Matches.tenantId] = tenantId
                        it[tournamentId] = UUID.fromString(request.tournamentId)
                        it[homeTeamId] = UUID.fromString(request.homeTeamId)
                        it[awayTeamId] = UUID.fromString(request.awayTeamId)
                        it[refereeId] = request.refereeId?.let { r -> UUID.fromString(r) }
                        it[venueId] = request.venueId?.let { v -> UUID.fromString(v) }
                        it[matchDate] = parseMatchDate(request.matchDate)
                        it[matchday] = request.matchday
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                    } get Matches.id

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
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val matchId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing match ID"))
                val request = call.receive<UpdateMatchRequest>()
                val now = OffsetDateTime.now()

                val HomeTeams = Teams.alias("home_teams")
                val AwayTeams = Teams.alias("away_teams")

                val match = transaction {
                    val existing = Matches.selectAll()
                        .where { (Matches.id eq matchId) and (Matches.tenantId eq tenantId) }
                        .firstOrNull() ?: throw NotFoundException("Match not found")
                    val newVersion = existing[Matches.syncVersion] + 1L

                    Matches.update({ (Matches.id eq matchId) and (Matches.tenantId eq tenantId) }) {
                        request.matchDate?.let { d -> it[matchDate] = parseMatchDate(d) }
                        request.matchday?.let { d -> it[matchday] = d }
                        request.status?.let { s -> it[status] = s }
                        request.homeScore?.let { s -> it[homeScore] = s }
                        request.awayScore?.let { s -> it[awayScore] = s }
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
                val tenantId = call.getTenantId()
                val matchId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing match ID"))
                val now = OffsetDateTime.now()
                transaction {
                    val updated = Matches.update({ (Matches.id eq matchId) and (Matches.tenantId eq tenantId) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Match not found")
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }

            post("/{id}/events") {
                val userId = call.getUserId()
                val matchId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing match ID"))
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
 * Normalizes a date string to OffsetDateTime, accepting common formats:
 *   "2026-05-01T15:00:00Z"   → ISO-8601 with timezone (ideal)
 *   "2026-05-01 15:00:00"    → space instead of T, no timezone → assumed UTC
 *   "2026-05-01T15:00:00"    → T but no timezone → assumed UTC
 *   "2026-05-01"             → date only → 00:00:00Z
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
    tenantId = this[Matches.tenantId].toString(),
    tournamentId = this[Matches.tournamentId].toString(),
    homeTeamId = this[Matches.homeTeamId].toString(),
    awayTeamId = this[Matches.awayTeamId].toString(),
    refereeId = this[Matches.refereeId]?.toString(),
    venueId = this[Matches.venueId]?.toString(),
    matchDate = this[Matches.matchDate].toString(),
    homeScore = this[Matches.homeScore],
    awayScore = this[Matches.awayScore],
    status = this[Matches.status],
    matchday = this[Matches.matchday],
    syncVersion = this[Matches.syncVersion],
    homeTeamName = this.getOrNull(homeAlias[Teams.name]),
    awayTeamName = this.getOrNull(awayAlias[Teams.name])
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
