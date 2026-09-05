package com.femexfut.routes

import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.getUserId
import com.femexfut.middleware.getUserRole
import com.femexfut.middleware.requireRole
import com.femexfut.models.ApiResponse
import com.femexfut.models.AssignVisorTournamentsRequest
import com.femexfut.models.ChangePasswordRequest
import com.femexfut.models.CreateUserRequest
import com.femexfut.models.UpdateUserRequest
import com.femexfut.services.UserService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

/**
 * Endpoints para gestión de usuarios dentro de un tenant L1.
 *
 *  GET    /admin/users                          → lista L2/DT/ARBITRO/VISOR del tenant
 *  POST   /admin/users                          → crear (auth matrix en service)
 *  PUT    /admin/users/{id}                     → editar
 *  PUT    /admin/users/{id}/toggle-active       → habilitar/inhabilitar
 *  DELETE /admin/users/{id}                     → soft delete
 *  PUT    /admin/users/{id}/visor-tournaments   → reasignar torneos a un VISOR
 *
 *  PUT    /me/password                          → cambiar la propia password
 */
fun Route.userRoutes(service: UserService = UserService()) {
    authenticate("auth-jwt") {
        route("/admin/users") {

            get {
                call.requireRole("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")
                val ownerL1Id = call.getOwnerL1Id()
                val list = service.list(ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = list))
            }

            post {
                call.requireRole("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val request = call.receive<CreateUserRequest>()
                // Si el actor es SUPER_ADMIN impersonando, lo tratamos como ADMIN_L1 a efectos de permisos
                val effectiveCreatorRole = if (actorRole == "SUPER_ADMIN") "ADMIN_L1" else actorRole
                val created = service.create(request, effectiveCreatorRole, actorId, ownerL1Id)
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = created))
            }

            put("/{id}") {
                call.requireRole("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                val request = call.receive<UpdateUserRequest>()
                val effectiveActorRole = if (actorRole == "SUPER_ADMIN") "ADMIN_L1" else actorRole
                val updated = service.update(id, request, effectiveActorRole, actorId, ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = updated))
            }

            put("/{id}/toggle-active") {
                call.requireRole("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                val effectiveActorRole = if (actorRole == "SUPER_ADMIN") "ADMIN_L1" else actorRole
                val updated = service.toggleActive(id, effectiveActorRole, actorId, ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = updated))
            }

            delete("/{id}") {
                call.requireRole("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                val effectiveActorRole = if (actorRole == "SUPER_ADMIN") "ADMIN_L1" else actorRole
                service.delete(id, effectiveActorRole, actorId, ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse<String>(success = true, data = "deleted"))
            }

            put("/{id}/visor-tournaments") {
                call.requireRole("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                val request = call.receive<AssignVisorTournamentsRequest>()
                val updated = service.assignTournamentsToVisor(id, request.tournamentIds, actorId, ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = updated))
            }
        }

        route("/me") {
            put("/password") {
                val userId = call.getUserId()
                val request = call.receive<ChangePasswordRequest>()
                service.changeOwnPassword(userId, request.currentPassword, request.newPassword)
                call.respond(HttpStatusCode.OK, ApiResponse<String>(success = true, data = "password updated"))
            }
        }
    }
}
