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
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

fun Route.tournamentRoutes() {
    authenticate("auth-jwt") {
        route("/tournaments") {
            get {
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val role = call.getUserRole()
                val tournaments = transaction {
                    val q = Tournaments.selectAll()
                        .where { (Tournaments.ownerL1Id eq ownerL1Id) and (Tournaments.isDeleted eq false) }
                    when (role) {
                        // DT ve sólo torneos donde alguno de sus equipos juega.
                        "DT" -> q.andWhere {
                            Tournaments.id inSubQuery (
                                Teams.select(Teams.tournamentId).where {
                                    Teams.id inSubQuery (
                                        DtTeams.select(DtTeams.teamId).where { DtTeams.userId eq userId }
                                    )
                                }
                            )
                        }
                        // VISOR ve sólo torneos asignados.
                        "VISOR" -> q.andWhere {
                            Tournaments.id inSubQuery (
                                VisorTournaments.select(VisorTournaments.tournamentId)
                                    .where { VisorTournaments.userId eq userId }
                            )
                        }
                    }
                    val rows = q.toList()
                    // Conteo de partidos vivos por torneo (para que la UI sepa si
                    // un torneo ACTIVE quedó sin partidos y vuelva a mostrar
                    // "Generar Jornadas").
                    val tournamentIds = rows.map { it[Tournaments.id] }.toSet()
                    val counts: Map<UUID, Long> = if (tournamentIds.isEmpty()) emptyMap() else
                        Matches.selectAll()
                            .where { (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) and (Matches.tournamentId inList tournamentIds) }
                            .groupingBy { it[Matches.tournamentId] }
                            .eachCount()
                            .mapValues { it.value.toLong() }
                    rows.map { it.toTournamentResponse(counts[it[Tournaments.id]]?.toInt() ?: 0) }
                }
                call.respond(ApiResponse(success = true, data = tournaments))
            }

            get("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val tournamentId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing tournament ID"))
                // Scope por rol: DT/VISOR sólo ven torneos visibles para ellos.
                if (!call.canSeeTournament(tournamentId, ownerL1Id)) throw NotFoundException("Tournament not found")
                val tournament = transaction {
                    val row = Tournaments.selectAll().where { (Tournaments.id eq tournamentId) and (Tournaments.ownerL1Id eq ownerL1Id) }
                        .firstOrNull() ?: throw NotFoundException("Tournament not found")
                    val matchCount = Matches.selectAll()
                        .where { (Matches.tournamentId eq tournamentId) and (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) }
                        .count().toInt()
                    row.toTournamentResponse(matchCount)
                }
                call.respond(ApiResponse(success = true, data = tournament))
            }

            put("/{id}") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val tournamentId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing tournament ID"))
                val request = call.receive<TournamentRequest>()
                val now = OffsetDateTime.now()
                val tournament = transaction {
                    val existing = Tournaments.selectAll()
                        .where { (Tournaments.id eq tournamentId) and (Tournaments.ownerL1Id eq ownerL1Id) }
                        .firstOrNull() ?: throw NotFoundException("Tournament not found")
                    val newVersion = existing[Tournaments.syncVersion] + 1L
                    Tournaments.update({ (Tournaments.id eq tournamentId) and (Tournaments.ownerL1Id eq ownerL1Id) }) {
                        it[name] = request.name
                        it[format] = request.format ?: "LEAGUE"
                        it[startersPerTeam] = request.startersPerTeam
                        it[substitutions] = request.substitutions
                        it[periodMinutes] = request.periodMinutes
                        it[substitutesCount] = request.substitutesCount
                        it[requiresBackupGoalkeeper] = request.requiresBackupGoalkeeper
                        it[minStaffCount] = request.minStaffCount
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                        it[syncVersion] = newVersion
                    }
                    Tournaments.selectAll().where { Tournaments.id eq tournamentId }.first().toTournamentResponse()
                }
                call.respond(ApiResponse(success = true, data = tournament))
            }

            delete("/{id}") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val tournamentId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing tournament ID"))
                val now = OffsetDateTime.now()
                transaction {
                    val updated = Tournaments.update({ (Tournaments.id eq tournamentId) and (Tournaments.ownerL1Id eq ownerL1Id) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Tournament not found")
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }

            post {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val request = call.receive<TournamentRequest>()
                val now = OffsetDateTime.now()

                val tournament = transaction {
                    val tournamentId = Tournaments.insert {
                        it[Tournaments.ownerL1Id] = ownerL1Id
                        it[name] = request.name
                        it[format] = request.format ?: "LEAGUE"
                        it[startDate] = request.startDate?.let { d -> LocalDate.parse(d) }
                        it[endDate] = request.endDate?.let { d -> LocalDate.parse(d) }
                        it[rules] = request.rules ?: "{}"
                        it[startersPerTeam] = request.startersPerTeam
                        it[substitutions] = request.substitutions
                        it[periodMinutes] = request.periodMinutes
                        it[substitutesCount] = request.substitutesCount
                        it[requiresBackupGoalkeeper] = request.requiresBackupGoalkeeper
                        it[minStaffCount] = request.minStaffCount
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[createdBy] = userId
                        it[lastModifiedBy] = userId
                    } get Tournaments.id

                    Tournaments.selectAll().where { Tournaments.id eq tournamentId }.first().toTournamentResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = tournament))
            }
        }
    }
}

private fun ResultRow.toTournamentResponse(matchCount: Int = 0) = TournamentResponse(
    id = this[Tournaments.id].toString(),
    ownerL1Id = this[Tournaments.ownerL1Id].toString(),
    name = this[Tournaments.name],
    format = this[Tournaments.format],
    status = this[Tournaments.status],
    startDate = this[Tournaments.startDate]?.toString(),
    endDate = this[Tournaments.endDate]?.toString(),
    rules = this[Tournaments.rules],
    syncVersion = this[Tournaments.syncVersion],
    matchCount = matchCount,
    startersPerTeam = this[Tournaments.startersPerTeam],
    substitutions = this[Tournaments.substitutions],
    periodMinutes = this[Tournaments.periodMinutes],
    substitutesCount = this[Tournaments.substitutesCount],
    requiresBackupGoalkeeper = this[Tournaments.requiresBackupGoalkeeper],
    minStaffCount = this[Tournaments.minStaffCount]
)
