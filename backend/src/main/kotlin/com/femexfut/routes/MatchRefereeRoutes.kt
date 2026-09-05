package com.femexfut.routes

import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.getUserId
import com.femexfut.middleware.requireFullAdmin
import com.femexfut.models.ApiResponse
import com.femexfut.models.SetMatchRefereesRequest
import com.femexfut.services.MatchRefereeService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.UUID

/**
 * Endpoints para asignación de árbitros a partidos.
 *
 *   GET /matches/{matchId}/referees   — cualquiera con acceso al partido
 *   PUT /matches/{matchId}/referees   — sólo full admin
 *
 * El listado en GET no se restringe explícitamente por rol porque cualquier
 * caller que pueda ver el partido (filtrado por ownerL1Id en MatchRoutes) ya
 * está autorizado a ver sus árbitros. Si el partido no está en el tenant del
 * caller, el service tira NotFoundException.
 */
fun Route.matchRefereeRoutes(service: MatchRefereeService = MatchRefereeService()) {
    authenticate("auth-jwt") {
        route("/matches/{matchId}/referees") {

            get {
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = UUID.fromString(call.parameters["matchId"] ?: throw IllegalArgumentException("Missing match ID"))
                val refs = service.list(matchId, ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = refs))
            }

            put {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val matchId = UUID.fromString(call.parameters["matchId"] ?: throw IllegalArgumentException("Missing match ID"))
                val request = call.receive<SetMatchRefereesRequest>()
                val refs = service.setAll(matchId, request, ownerL1Id, actorId)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = refs))
            }
        }
    }
}
