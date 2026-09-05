package com.femexfut.routes

import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.getUserId
import com.femexfut.middleware.requireFullAdmin
import com.femexfut.models.ApiResponse
import com.femexfut.models.CreatePlayerSuspensionRequest
import com.femexfut.models.UpdatePlayerSuspensionRequest
import com.femexfut.services.PlayerSuspensionService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

/**
 * Endpoints de suspensiones de jugadores (V7 / Fase D-3).
 *
 *   GET    /admin/suspensions               — list (filtros: activeOnly, playerId, teamId)
 *   GET    /admin/suspensions/{id}          — get one
 *   POST   /admin/suspensions               — create (full admin)
 *   PUT    /admin/suspensions/{id}          — update (full admin)
 *   DELETE /admin/suspensions/{id}          — cancel (full admin)
 *   GET    /players/{playerId}/suspensions  — todas las del jugador (activas + histórico)
 */
fun Route.playerSuspensionRoutes(
    service: PlayerSuspensionService = PlayerSuspensionService()
) {
    authenticate("auth-jwt") {
        route("/admin/suspensions") {
            get {
                val ownerL1Id = call.getOwnerL1Id()
                val activeOnly = call.request.queryParameters["activeOnly"]?.toBoolean() ?: false
                val playerId = call.request.queryParameters["playerId"]?.let { UUID.fromString(it) }
                val teamId = call.request.queryParameters["teamId"]?.let { UUID.fromString(it) }
                val list = service.list(ownerL1Id, activeOnly, playerId, teamId)
                call.respond(ApiResponse(success = true, data = list))
            }

            get("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                val s = service.getById(id, ownerL1Id)
                call.respond(ApiResponse(success = true, data = s))
            }

            post {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val req = call.receive<CreatePlayerSuspensionRequest>()
                val created = service.create(req, actorId, ownerL1Id)
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = created))
            }

            put("/{id}") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                val req = call.receive<UpdatePlayerSuspensionRequest>()
                val updated = service.update(id, req, actorId, ownerL1Id)
                call.respond(ApiResponse(success = true, data = updated))
            }

            delete("/{id}") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                service.cancel(id, actorId, ownerL1Id)
                call.respond(ApiResponse(success = true, data = "Cancelled"))
            }
        }

        get("/players/{playerId}/suspensions") {
            val ownerL1Id = call.getOwnerL1Id()
            val playerId = UUID.fromString(call.parameters["playerId"] ?: throw IllegalArgumentException("Missing playerId"))
            val list = service.list(ownerL1Id, activeOnly = false, playerId = playerId)
            call.respond(ApiResponse(success = true, data = list))
        }
    }
}
