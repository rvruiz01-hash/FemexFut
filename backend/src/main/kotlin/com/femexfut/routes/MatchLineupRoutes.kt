package com.femexfut.routes

import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.getUserId
import com.femexfut.middleware.getUserRole
import com.femexfut.models.ApiResponse
import com.femexfut.models.MatchLineupRequest
import com.femexfut.services.MatchLineupService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

/**
 * Endpoints de alineaciones por partido.
 *
 *   GET /matches/{matchId}/lineups            — ambos equipos
 *   GET /matches/{matchId}/lineups/{teamId}   — un equipo (DRAFT vacío si no existe)
 *   PUT /matches/{matchId}/lineups/{teamId}   — upsert (full admin / DT del team / árbitro asignado)
 */
fun Route.matchLineupRoutes(service: MatchLineupService = MatchLineupService()) {
    authenticate("auth-jwt") {
        route("/matches/{matchId}/lineups") {

            get {
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = UUID.fromString(call.parameters["matchId"] ?: throw IllegalArgumentException("Missing match ID"))
                val lineups = service.list(matchId, ownerL1Id)
                call.respond(ApiResponse(success = true, data = lineups))
            }

            get("/{teamId}") {
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = UUID.fromString(call.parameters["matchId"] ?: throw IllegalArgumentException("Missing match ID"))
                val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
                val lineup = service.getOrEmpty(matchId, teamId, ownerL1Id)
                call.respond(ApiResponse(success = true, data = lineup))
            }

            put("/{teamId}") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"] ?: throw IllegalArgumentException("Missing match ID"))
                val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
                val request = call.receive<MatchLineupRequest>()
                val saved = service.save(matchId, teamId, request, actorId, actorRole, ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = saved))
            }
        }
    }
}
