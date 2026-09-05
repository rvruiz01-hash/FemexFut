package com.femexfut.routes

import com.femexfut.config.AuthorizationException
import com.femexfut.config.NotFoundException
import com.femexfut.middleware.*
import com.femexfut.models.*
import io.ktor.http.*
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

fun Route.teamRoutes() {
    authenticate("auth-jwt") {
        route("/teams") {

            // GET /teams — lista filtrada por rol:
            //  - Full admin (L1/L2/SUPER) o ARBITRO → todos los equipos del tenant
            //  - DT → sólo los equipos asignados via dt_teams
            //  - VISOR → sólo los equipos cuyo torneo está en visor_tournaments
            get {
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val role = call.getUserRole()
                val teams = transaction {
                    val base = teamsWithDt()
                        .where { (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
                    when (role) {
                        "DT" -> base.andWhere {
                            Teams.id inSubQuery (
                                DtTeams.select(DtTeams.teamId).where { DtTeams.userId eq userId }
                            )
                        }
                        "VISOR" -> base.andWhere {
                            Teams.tournamentId inSubQuery (
                                VisorTournaments.select(VisorTournaments.tournamentId)
                                    .where { VisorTournaments.userId eq userId }
                            )
                        }
                    }
                    base.map { it.toTeamResponse() }
                }
                call.respond(ApiResponse(success = true, data = teams))
            }

            // GET /teams/{id} — equipo con su DT.
            get("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val teamId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing team ID"))
                // Scope por rol: DT/VISOR sólo ven equipos visibles para ellos.
                // Devolvemos NotFound (no 403) para no leakear existencia.
                if (!call.canSeeTeam(teamId, ownerL1Id)) throw NotFoundException("Team not found")
                val team = transaction {
                    teamsWithDt()
                        .where { (Teams.id eq teamId) and (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
                        .firstOrNull()?.toTeamResponse() ?: throw NotFoundException("Team not found")
                }
                call.respond(ApiResponse(success = true, data = team))
            }

            // POST /teams — crear equipo (opcionalmente con DT asignado).
            post {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val request = call.receive<TeamRequest>()
                val now = OffsetDateTime.now()

                val team = transaction {
                    val teamId = Teams.insert {
                        it[Teams.ownerL1Id] = ownerL1Id
                        it[tournamentId] = UUID.fromString(request.tournamentId)
                        it[name] = request.name
                        it[shortName] = request.shortName
                        it[logoUrl] = request.logoUrl
                        it[colors] = request.colors ?: "{}"
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[createdBy] = userId
                        it[lastModifiedBy] = userId
                    } get Teams.id

                    // Asignación opcional de DT. Si viene un dtUserId, validar y asignar.
                    request.dtUserId?.takeIf { it.isNotBlank() }?.let { dtIdStr ->
                        assignDtToTeam(
                            teamId = teamId,
                            dtUserId = UUID.fromString(dtIdStr),
                            ownerL1Id = ownerL1Id,
                            assignedBy = userId,
                            now = now
                        )
                    }

                    teamsWithDt()
                        .where { Teams.id eq teamId }
                        .first().toTeamResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = team))
            }

            // PUT /teams/{id} — actualizar equipo + sincronizar DT.
            put("/{id}") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val teamId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing team ID"))
                val request = call.receive<TeamRequest>()
                val now = OffsetDateTime.now()

                val team = transaction {
                    val updated = Teams.update({ (Teams.id eq teamId) and (Teams.ownerL1Id eq ownerL1Id) }) {
                        it[name] = request.name
                        it[tournamentId] = UUID.fromString(request.tournamentId)
                        it[shortName] = request.shortName
                        it[logoUrl] = request.logoUrl
                        it[colors] = request.colors ?: "{}"
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                        it[syncVersion] = Teams.syncVersion + 1L
                    }
                    if (updated == 0) throw NotFoundException("Team not found")

                    // Sincronizar asignación de DT:
                    //  - Borrar TODAS las asignaciones previas del equipo
                    //  - Si viene un dtUserId no vacío, validar y crear la nueva
                    DtTeams.deleteWhere { DtTeams.teamId eq teamId }

                    request.dtUserId?.takeIf { it.isNotBlank() }?.let { dtIdStr ->
                        assignDtToTeam(
                            teamId = teamId,
                            dtUserId = UUID.fromString(dtIdStr),
                            ownerL1Id = ownerL1Id,
                            assignedBy = userId,
                            now = now
                        )
                    }

                    teamsWithDt()
                        .where { Teams.id eq teamId }
                        .first().toTeamResponse()
                }
                call.respond(ApiResponse(success = true, data = team))
            }

            // POST /teams/{id}/replicate — duplica equipo (+ players + DT) en otro torneo del mismo tenant.
            post("/{id}/replicate") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val sourceId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing team ID"))
                val request = call.receive<ReplicateTeamRequest>()
                val targetTournamentId = UUID.fromString(request.targetTournamentId)
                val now = OffsetDateTime.now()

                // Pre-check fuera de la transacción para poder devolver 400 con mensaje custom.
                val sourceTournamentId = transaction {
                    Teams.selectAll()
                        .where { (Teams.id eq sourceId) and (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
                        .firstOrNull()?.get(Teams.tournamentId)
                } ?: throw NotFoundException("Team not found")

                if (sourceTournamentId == targetTournamentId) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        buildJsonObject {
                            put("success", JsonPrimitive(false))
                            put("error", JsonPrimitive("SAME_TOURNAMENT"))
                            put("message", JsonPrimitive("El torneo destino debe ser distinto al origen"))
                        }
                    )
                    return@post
                }

                // Pre-check duplicado de nombre en el torneo destino. Si ya hay
                // un equipo con el mismo nombre (case-insensitive) en target,
                // tiramos 409 — sin tocar la transacción de inserción.
                val sourceName = transaction {
                    Teams.selectAll().where { Teams.id eq sourceId }.first()[Teams.name]
                }
                val nameTaken = transaction {
                    Teams.selectAll()
                        .where {
                            (Teams.tournamentId eq targetTournamentId) and
                            (Teams.ownerL1Id eq ownerL1Id) and
                            (Teams.isDeleted eq false) and
                            (Teams.name.lowerCase() eq sourceName.lowercase())
                        }.any()
                }
                if (nameTaken) {
                    call.respond(
                        HttpStatusCode.Conflict,
                        buildJsonObject {
                            put("success", JsonPrimitive(false))
                            put("error", JsonPrimitive("DUPLICATE_NAME"))
                            put("message", JsonPrimitive("Ya existe un equipo llamado \"$sourceName\" en el torneo destino"))
                        }
                    )
                    return@post
                }

                val newTeam = transaction {
                    val source = Teams.selectAll()
                        .where { (Teams.id eq sourceId) and (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
                        .first()

                    val targetExists = Tournaments.selectAll()
                        .where {
                            (Tournaments.id eq targetTournamentId) and
                            (Tournaments.ownerL1Id eq ownerL1Id) and
                            (Tournaments.isDeleted eq false)
                        }.any()
                    if (!targetExists) throw NotFoundException("Target tournament not found")

                    val newTeamId = Teams.insert {
                        it[Teams.ownerL1Id] = ownerL1Id
                        it[tournamentId] = targetTournamentId
                        it[name] = source[Teams.name]
                        it[shortName] = source[Teams.shortName]
                        it[logoUrl] = source[Teams.logoUrl]
                        it[colors] = source[Teams.colors]
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[createdBy] = userId
                        it[lastModifiedBy] = userId
                    } get Teams.id

                    // Replicar DT si existe
                    val srcDt = DtTeams.selectAll().where { DtTeams.teamId eq sourceId }.firstOrNull()
                    if (srcDt != null) {
                        DtTeams.insert {
                            it[DtTeams.userId] = srcDt[DtTeams.userId]
                            it[DtTeams.teamId] = newTeamId
                            it[assignedAt] = now
                            it[DtTeams.assignedBy] = userId
                        }
                    }

                    // Replicar jugadores
                    val players = Players.selectAll()
                        .where { (Players.teamId eq sourceId) and (Players.isDeleted eq false) }
                        .toList()
                    players.forEach { p ->
                        Players.insert {
                            it[Players.ownerL1Id] = ownerL1Id
                            it[teamId] = newTeamId
                            it[name] = p[Players.name]
                            it[jerseyNumber] = p[Players.jerseyNumber]
                            it[position] = p[Players.position]
                            it[birthDate] = p[Players.birthDate]
                            it[photoUrl] = p[Players.photoUrl]
                            it[curp] = p[Players.curp]
                            it[createdAt] = now
                            it[updatedAt] = now
                            it[lastModifiedAt] = now
                            it[createdBy] = userId
                            it[lastModifiedBy] = userId
                        }
                    }

                    teamsWithDt().where { Teams.id eq newTeamId }.first().toTeamResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = newTeam))
            }

            delete("/{id}") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val teamId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing team ID"))
                val now = OffsetDateTime.now()
                transaction {
                    val updated = Teams.update({ (Teams.id eq teamId) and (Teams.ownerL1Id eq ownerL1Id) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Team not found")
                    // No tocamos dt_teams: si después se "rescata" el equipo (undelete),
                    // mantiene su DT. La cascada total sólo ocurre en hard delete de la org.
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }
        }
    }
}

// ── Helpers privados ──

/**
 * Query base que trae cada Team con su DT (si tiene), via left join sobre
 * dt_teams + users. Si el equipo no tiene DT asignado, los campos del DT
 * vienen NULL.
 */
private fun teamsWithDt() =
    Teams
        .leftJoin(DtTeams, { Teams.id }, { DtTeams.teamId })
        .leftJoin(Users, { DtTeams.userId }, { Users.id })
        .selectAll()

/**
 * Inserta una fila en dt_teams asignando un DT al equipo. Valida que:
 *  - el user exista, no esté eliminado y pertenezca al mismo ownerL1Id
 *  - el user tenga role=DT
 * Si no cumple, tira AuthorizationException (403) o NotFoundException (404).
 *
 * Asume que ya se borraron asignaciones previas si esto es un update.
 */
private fun assignDtToTeam(
    teamId: UUID,
    dtUserId: UUID,
    ownerL1Id: UUID,
    assignedBy: UUID,
    now: OffsetDateTime
) {
    val dtUser = Users.selectAll()
        .where { (Users.id eq dtUserId) and (Users.isDeleted eq false) }
        .firstOrNull() ?: throw NotFoundException("DT user not found")

    if (dtUser[Users.ownerL1Id] != ownerL1Id) {
        throw AuthorizationException("Cannot assign a DT from a different organization")
    }
    if (dtUser[Users.role] != "DT") {
        throw AuthorizationException("User is not a DT (role=${dtUser[Users.role]})")
    }

    DtTeams.insert {
        it[DtTeams.userId] = dtUserId
        it[DtTeams.teamId] = teamId
        it[assignedAt] = now
        it[DtTeams.assignedBy] = assignedBy
    }
}

/**
 * Mapea una fila de la query con leftJoin a TeamResponse.
 * Los campos del DT pueden ser NULL si el equipo no tiene asignación.
 */
private fun ResultRow.toTeamResponse(): TeamResponse {
    // Para columnas non-null que vienen de un left join, getOrNull evita
    // NullPointerException cuando el lado derecho del join no matcheó.
    val dtId = this.getOrNull(DtTeams.userId)
    val dtName = if (dtId != null) this.getOrNull(Users.name) else null

    return TeamResponse(
        id = this[Teams.id].toString(),
        ownerL1Id = this[Teams.ownerL1Id].toString(),
        tournamentId = this[Teams.tournamentId].toString(),
        name = this[Teams.name],
        shortName = this[Teams.shortName],
        logoUrl = this[Teams.logoUrl],
        colors = this[Teams.colors],
        syncVersion = this[Teams.syncVersion],
        dtUserId = dtId?.toString(),
        dtName = dtName
    )
}
