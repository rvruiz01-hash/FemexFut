package com.femexfut.routes

import com.femexfut.middleware.getUserId
import com.femexfut.middleware.requireRole
import com.femexfut.models.ApiResponse
import com.femexfut.models.OrganizationRequest
import com.femexfut.services.OrganizationService
import com.femexfut.services.SlugConflictException
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

/**
 * Endpoints para gestión de organizaciones (ADMIN_L1 users).
 * Todos restringidos a SUPER_ADMIN.
 *
 *  GET    /admin/organizations           → lista
 *  GET    /admin/organizations/check-slug?slug=xxx → disponibilidad + sugerencia
 *  POST   /admin/organizations           → crear (puede devolver 409 con sugerencia)
 *  PUT    /admin/organizations/:id/toggle-active → habilitar/inhabilitar
 *  DELETE /admin/organizations/:id       → hard delete en cascada
 */
fun Route.organizationRoutes(service: OrganizationService = OrganizationService()) {
    authenticate("auth-jwt") {
        route("/admin/organizations") {

            get {
                call.requireRole("SUPER_ADMIN")
                val list = service.list()
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = list))
            }

            get("/check-slug") {
                call.requireRole("SUPER_ADMIN")
                val slug = call.request.queryParameters["slug"]
                    ?: throw IllegalArgumentException("Missing 'slug' query parameter")
                val result = service.checkSlug(slug)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = result))
            }

            post {
                call.requireRole("SUPER_ADMIN")
                val actorId = call.getUserId()
                val request = call.receive<OrganizationRequest>()

                try {
                    val created = service.create(request, actorId)
                    call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = created))
                } catch (e: SlugConflictException) {
                    // 409: el cliente debe mostrar la sugerencia y reenviar con acceptAutoSlug=true
                    call.respond(
                        HttpStatusCode.Conflict,
                        ApiResponse<Map<String, String>>(
                            success = false,
                            data = mapOf("suggestion" to e.suggestion),
                            error = "SLUG_TAKEN"
                        )
                    )
                }
            }

            put("/{id}/toggle-active") {
                call.requireRole("SUPER_ADMIN")
                val actorId = call.getUserId()
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                val updated = service.toggleActive(id, actorId)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = updated))
            }

            delete("/{id}") {
                call.requireRole("SUPER_ADMIN")
                val id = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing id"))
                service.deleteCascade(id)
                call.respond(HttpStatusCode.OK, ApiResponse<String>(success = true, data = "deleted"))
            }
        }
    }
}
