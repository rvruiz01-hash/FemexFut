package com.femexfut.routes

import com.femexfut.middleware.*
import com.femexfut.models.ApiResponse
import com.femexfut.models.TeamStaffRequest
import com.femexfut.services.TeamStaffService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

/**
 * Endpoints del cuerpo técnico por equipo.
 *
 *   GET    /teams/{teamId}/staff       — list (DT/admin/L1/L2/ARBITRO/VISOR según scope normal)
 *   POST   /teams/{teamId}/staff       — create (requireDtOrFullAdmin)
 *   PUT    /teams/{teamId}/staff/{id}  — update
 *   DELETE /teams/{teamId}/staff/{id}  — soft delete
 */
fun Route.teamStaffRoutes(service: TeamStaffService = TeamStaffService()) {
    authenticate("auth-jwt") {
        route("/teams/{teamId}/staff") {

            get {
                val ownerL1Id = call.getOwnerL1Id()
                val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
                val staff = service.list(teamId, ownerL1Id)
                call.respond(ApiResponse(success = true, data = staff))
            }

            post {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
                call.requireDtOrFullAdmin(teamId)
                val request = call.receive<TeamStaffRequest>()
                val created = service.create(teamId, request, ownerL1Id, actorId)
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = created))
            }

            put("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
                val staffId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing staff ID"))
                call.requireDtOrFullAdmin(teamId)
                val request = call.receive<TeamStaffRequest>()
                val updated = service.update(teamId, staffId, request, ownerL1Id, actorId)
                call.respond(ApiResponse(success = true, data = updated))
            }

            delete("/{id}") {
                val ownerL1Id = call.getOwnerL1Id()
                val teamId = UUID.fromString(call.parameters["teamId"] ?: throw IllegalArgumentException("Missing team ID"))
                val staffId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing staff ID"))
                call.requireDtOrFullAdmin(teamId)
                service.delete(teamId, staffId, ownerL1Id)
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }
        }
    }
}
