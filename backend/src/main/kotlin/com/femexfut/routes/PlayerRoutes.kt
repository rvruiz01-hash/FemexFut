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
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

fun Route.playerRoutes() {
    authenticate("auth-jwt") {
        route("/players") {
            get {
                val tenantId = call.getTenantId()
                val teamId = call.request.queryParameters["teamId"]?.let { UUID.fromString(it) }
                val players = transaction {
                    val query = Players.selectAll().where { (Players.tenantId eq tenantId) and (Players.isDeleted eq false) }
                    if (teamId != null) {
                        query.andWhere { Players.teamId eq teamId }
                    }
                    query.map { it.toPlayerResponse() }
                }
                call.respond(ApiResponse(success = true, data = players))
            }

            post {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val request = call.receive<PlayerRequest>()
                val now = OffsetDateTime.now()

                val player = transaction {
                    val playerId = Players.insert {
                        it[Players.tenantId] = tenantId
                        it[teamId] = UUID.fromString(request.teamId)
                        it[name] = request.name
                        it[jerseyNumber] = request.jerseyNumber
                        it[position] = request.position
                        it[birthDate] = request.birthDate?.let { d -> LocalDate.parse(d) }
                        it[photoUrl] = request.photoUrl
                        it[curp] = request.curp
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                    } get Players.id

                    Players.selectAll().where { Players.id eq playerId }.first().toPlayerResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = player))
            }

            delete("/{id}") {
                val tenantId = call.getTenantId()
                val playerId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing player ID"))
                val now = OffsetDateTime.now()
                transaction {
                    val updated = Players.update({ (Players.id eq playerId) and (Players.tenantId eq tenantId) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Player not found")
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }

            put("/{id}") {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val playerId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing player ID"))
                val request = call.receive<PlayerRequest>()
                val now = OffsetDateTime.now()

                val player = transaction {
                    val updated = Players.update({ (Players.id eq playerId) and (Players.tenantId eq tenantId) }) {
                        it[teamId] = UUID.fromString(request.teamId)
                        it[name] = request.name
                        it[jerseyNumber] = request.jerseyNumber
                        it[position] = request.position
                        it[birthDate] = request.birthDate?.let { d -> LocalDate.parse(d) }
                        it[photoUrl] = request.photoUrl
                        it[curp] = request.curp
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                        it[syncVersion] = Players.syncVersion + 1L
                    }
                    if (updated == 0) throw NotFoundException("Player not found")
                    Players.selectAll().where { Players.id eq playerId }.first().toPlayerResponse()
                }
                call.respond(ApiResponse(success = true, data = player))
            }
        }

        get("/teams/{teamId}/players") {
            val tenantId = call.getTenantId()
            val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
            val players = transaction {
                Players.selectAll().where {
                    (Players.tenantId eq tenantId) and (Players.teamId eq teamId) and (Players.isDeleted eq false)
                }.map { it.toPlayerResponse() }
            }
            call.respond(ApiResponse(success = true, data = players))
        }
    }
}

private fun ResultRow.toPlayerResponse() = PlayerResponse(
    id = this[Players.id].toString(),
    tenantId = this[Players.tenantId].toString(),
    teamId = this[Players.teamId].toString(),
    name = this[Players.name],
    jerseyNumber = this[Players.jerseyNumber],
    position = this[Players.position],
    birthDate = this[Players.birthDate]?.toString(),
    photoUrl = this[Players.photoUrl],
    curp = this[Players.curp],
    isActive = this[Players.isActive]
)
