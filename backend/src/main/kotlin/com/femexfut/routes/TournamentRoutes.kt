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
                val tenantId = call.getTenantId()
                val tournaments = transaction {
                    Tournaments.selectAll().where { (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false) }
                        .map { it.toTournamentResponse() }
                }
                call.respond(ApiResponse(success = true, data = tournaments))
            }

            get("/{id}") {
                val tenantId = call.getTenantId()
                val tournamentId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing tournament ID"))
                val tournament = transaction {
                    Tournaments.selectAll().where { (Tournaments.id eq tournamentId) and (Tournaments.tenantId eq tenantId) }
                        .firstOrNull()?.toTournamentResponse() ?: throw NotFoundException("Tournament not found")
                }
                call.respond(ApiResponse(success = true, data = tournament))
            }

            put("/{id}") {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val tournamentId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing tournament ID"))
                val request = call.receive<TournamentRequest>()
                val now = OffsetDateTime.now()
                val tournament = transaction {
                    val existing = Tournaments.selectAll()
                        .where { (Tournaments.id eq tournamentId) and (Tournaments.tenantId eq tenantId) }
                        .firstOrNull() ?: throw NotFoundException("Tournament not found")
                    val newVersion = existing[Tournaments.syncVersion] + 1L
                    Tournaments.update({ (Tournaments.id eq tournamentId) and (Tournaments.tenantId eq tenantId) }) {
                        it[name] = request.name
                        it[format] = request.format ?: "LEAGUE"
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
                val tenantId = call.getTenantId()
                val tournamentId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing tournament ID"))
                val now = OffsetDateTime.now()
                transaction {
                    val updated = Tournaments.update({ (Tournaments.id eq tournamentId) and (Tournaments.tenantId eq tenantId) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Tournament not found")
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }

            post {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val request = call.receive<TournamentRequest>()
                val now = OffsetDateTime.now()

                val tournament = transaction {
                    val tournamentId = Tournaments.insert {
                        it[Tournaments.tenantId] = tenantId
                        it[seasonId] = request.seasonId?.let { s -> UUID.fromString(s) }
                        it[name] = request.name
                        it[format] = request.format ?: "LEAGUE"
                        it[startDate] = request.startDate?.let { d -> LocalDate.parse(d) }
                        it[endDate] = request.endDate?.let { d -> LocalDate.parse(d) }
                        it[rules] = request.rules ?: "{}"
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                    } get Tournaments.id

                    Tournaments.selectAll().where { Tournaments.id eq tournamentId }.first().toTournamentResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = tournament))
            }
        }
    }
}

private fun ResultRow.toTournamentResponse() = TournamentResponse(
    id = this[Tournaments.id].toString(),
    tenantId = this[Tournaments.tenantId].toString(),
    name = this[Tournaments.name],
    format = this[Tournaments.format],
    status = this[Tournaments.status],
    seasonId = this[Tournaments.seasonId]?.toString(),
    startDate = this[Tournaments.startDate]?.toString(),
    endDate = this[Tournaments.endDate]?.toString(),
    rules = this[Tournaments.rules],
    syncVersion = this[Tournaments.syncVersion]
)
