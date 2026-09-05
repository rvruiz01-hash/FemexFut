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
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val role = call.getUserRole()
                val teamId = call.request.queryParameters["teamId"]?.let { UUID.fromString(it) }
                val players = transaction {
                    val query = Players.selectAll().where { (Players.ownerL1Id eq ownerL1Id) and (Players.isDeleted eq false) }
                    if (teamId != null) {
                        query.andWhere { Players.teamId eq teamId }
                    }
                    when (role) {
                        "DT" -> query.andWhere {
                            Players.teamId inSubQuery (
                                DtTeams.select(DtTeams.teamId).where { DtTeams.userId eq userId }
                            )
                        }
                        "VISOR" -> query.andWhere {
                            Players.teamId inSubQuery (
                                Teams.select(Teams.id).where {
                                    Teams.tournamentId inSubQuery (
                                        VisorTournaments.select(VisorTournaments.tournamentId)
                                            .where { VisorTournaments.userId eq userId }
                                    )
                                }
                            )
                        }
                    }
                    query.map { it.toPlayerResponse() }
                }
                call.respond(ApiResponse(success = true, data = players))
            }

            post {
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val request = call.receive<PlayerRequest>()
                // Permitir L1/L2/SUPER siempre, o DT si el team destino está en sus dt_teams.
                call.requireDtOrFullAdmin(UUID.fromString(request.teamId))
                val now = OffsetDateTime.now()

                val player = transaction {
                    val playerId = Players.insert {
                        it[Players.ownerL1Id] = ownerL1Id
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
                        it[createdBy] = userId
                        it[lastModifiedBy] = userId
                    } get Players.id

                    Players.selectAll().where { Players.id eq playerId }.first().toPlayerResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = player))
            }

            delete("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val playerId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing player ID"))
                val now = OffsetDateTime.now()
                // Lookup del team del player para validar ownership de DT
                val existingTeamId = transaction {
                    Players.selectAll()
                        .where { (Players.id eq playerId) and (Players.ownerL1Id eq ownerL1Id) }
                        .firstOrNull()?.get(Players.teamId)
                } ?: throw NotFoundException("Player not found")
                call.requireDtOrFullAdmin(existingTeamId)
                transaction {
                    val updated = Players.update({ (Players.id eq playerId) and (Players.ownerL1Id eq ownerL1Id) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Player not found")
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }

            put("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val playerId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing player ID"))
                val request = call.receive<PlayerRequest>()
                val now = OffsetDateTime.now()
                // Lookup del team actual del player para validar (DT no puede mover players a otro team que no sea suyo)
                val existingTeamId = transaction {
                    Players.selectAll()
                        .where { (Players.id eq playerId) and (Players.ownerL1Id eq ownerL1Id) }
                        .firstOrNull()?.get(Players.teamId)
                } ?: throw NotFoundException("Player not found")
                call.requireDtOrFullAdmin(existingTeamId)
                // Si DT intenta cambiar el team a uno que no es suyo → 403
                val newTeamId = UUID.fromString(request.teamId)
                if (newTeamId != existingTeamId) {
                    call.requireDtOrFullAdmin(newTeamId)
                }

                val player = transaction {
                    val updated = Players.update({ (Players.id eq playerId) and (Players.ownerL1Id eq ownerL1Id) }) {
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
            val ownerL1Id = call.getOwnerL1Id()
            val userId = call.getUserId()
            val role = call.getUserRole()
            val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
            // Para DT/VISOR validamos que el team pedido esté en su scope; si no, 403.
            transaction {
                when (role) {
                    "DT" -> {
                        val ok = DtTeams.selectAll()
                            .where { (DtTeams.userId eq userId) and (DtTeams.teamId eq teamId) }.any()
                        if (!ok) throw com.femexfut.config.AuthorizationException("Equipo no asignado")
                    }
                    "VISOR" -> {
                        val ok = Teams.selectAll().where {
                            (Teams.id eq teamId) and
                            (Teams.tournamentId inSubQuery (
                                VisorTournaments.select(VisorTournaments.tournamentId)
                                    .where { VisorTournaments.userId eq userId }
                            ))
                        }.any()
                        if (!ok) throw com.femexfut.config.AuthorizationException("Equipo no asignado")
                    }
                }
            }
            val players = transaction {
                Players.selectAll().where {
                    (Players.ownerL1Id eq ownerL1Id) and (Players.teamId eq teamId) and (Players.isDeleted eq false)
                }.map { it.toPlayerResponse() }
            }
            call.respond(ApiResponse(success = true, data = players))
        }
    }
}

private fun ResultRow.toPlayerResponse() = PlayerResponse(
    id = this[Players.id].toString(),
    ownerL1Id = this[Players.ownerL1Id].toString(),
    teamId = this[Players.teamId].toString(),
    name = this[Players.name],
    jerseyNumber = this[Players.jerseyNumber],
    position = this[Players.position],
    birthDate = this[Players.birthDate]?.toString(),
    photoUrl = this[Players.photoUrl],
    curp = this[Players.curp]
)
