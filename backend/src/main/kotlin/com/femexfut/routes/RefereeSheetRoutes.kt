package com.femexfut.routes

import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.getUserId
import com.femexfut.middleware.getUserRole
import com.femexfut.models.ApiResponse
import com.femexfut.models.CloseRefereeSheetRequest
import com.femexfut.models.DefaultRefereeSheetRequest
import com.femexfut.models.MatchEventRefereeRequest
import com.femexfut.models.SaveSignaturesRequest
import com.femexfut.models.UpdateRefereeSheetRequest
import com.femexfut.models.MatchRefereeSheets
import com.femexfut.models.Matches
import com.femexfut.services.PdfGenerationService
import com.femexfut.services.RefereeSheetService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

/**
 * Endpoints de la cédula arbitral (V6 / Fase D-1).
 *
 *   GET    /matches/{matchId}/referee-sheet               — leer cédula + events
 *   PUT    /matches/{matchId}/referee-sheet               — actualizar resumen/capitanes
 *   POST   /matches/{matchId}/referee-sheet/close         — cerrar
 *   POST   /matches/{matchId}/referee-sheet/default       — marcar DEFAULT
 *   POST   /matches/{matchId}/referee-sheet/reopen        — reabrir (solo admin)
 *   POST   /matches/{matchId}/referee-sheet/events        — agregar evento
 *   PUT    /matches/{matchId}/referee-sheet/events/{id}   — editar evento
 *   DELETE /matches/{matchId}/referee-sheet/events/{id}   — borrar evento (soft)
 */
fun Route.refereeSheetRoutes(
    service: RefereeSheetService = RefereeSheetService(),
    pdfService: PdfGenerationService = PdfGenerationService()
) {
    authenticate("auth-jwt") {
        route("/matches/{matchId}/referee-sheet") {
            get("/pdf") {
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val pdfUrl = transaction {
                    val matchExists = Matches.selectAll().where {
                        (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false)
                    }.any()
                    if (!matchExists) return@transaction null
                    MatchRefereeSheets.selectAll()
                        .where { MatchRefereeSheets.matchId eq matchId }
                        .firstOrNull()?.get(MatchRefereeSheets.pdfUrl)
                }
                if (pdfUrl.isNullOrBlank()) {
                    call.respond(HttpStatusCode.NotFound,
                        mapOf("error" to "PDF aún no disponible. Cerrá la cédula primero."))
                    return@get
                }
                val file = pdfService.resolveFile(pdfUrl)
                if (file == null) {
                    call.respond(HttpStatusCode.NotFound,
                        mapOf("error" to "El archivo PDF no se encuentra en disco."))
                    return@get
                }
                val shortId = matchId.toString().take(8)
                call.response.headers.append(
                    HttpHeaders.ContentDisposition,
                    "inline; filename=\"cedula-$shortId.pdf\""
                )
                call.respondFile(file)
            }

            get {
                val ownerL1Id = call.getOwnerL1Id()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val sheet = service.getByMatch(matchId, ownerL1Id)
                call.respond(ApiResponse(success = true, data = sheet))
            }

            put {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val req = call.receive<UpdateRefereeSheetRequest>()
                val sheet = service.update(matchId, req, actorId, actorRole, ownerL1Id)
                call.respond(ApiResponse(success = true, data = sheet))
            }

            post("/close") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val req = call.receive<CloseRefereeSheetRequest>()
                val sheet = service.close(matchId, req, actorId, actorRole, ownerL1Id)
                call.respond(ApiResponse(success = true, data = sheet))
            }

            post("/default") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val req = call.receive<DefaultRefereeSheetRequest>()
                val sheet = service.markDefault(matchId, req, actorId, actorRole, ownerL1Id)
                call.respond(ApiResponse(success = true, data = sheet))
            }

            post("/signatures") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val req = call.receive<SaveSignaturesRequest>()
                val sheet = service.saveSignatures(matchId, req, actorId, actorRole, ownerL1Id)
                call.respond(ApiResponse(success = true, data = sheet))
            }

            post("/reopen") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val sheet = service.reopen(matchId, actorId, actorRole, ownerL1Id)
                call.respond(ApiResponse(success = true, data = sheet))
            }

            post("/events") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val req = call.receive<MatchEventRefereeRequest>()
                val event = service.addEvent(matchId, req, actorId, actorRole, ownerL1Id)
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = event))
            }

            put("/events/{eventId}") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val eventId = UUID.fromString(call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID"))
                val req = call.receive<MatchEventRefereeRequest>()
                val event = service.updateEvent(matchId, eventId, req, actorId, actorRole, ownerL1Id)
                call.respond(ApiResponse(success = true, data = event))
            }

            delete("/events/{eventId}") {
                val ownerL1Id = call.getOwnerL1Id()
                val actorId = call.getUserId()
                val actorRole = call.getUserRole()
                val matchId = UUID.fromString(call.parameters["matchId"]
                    ?: throw IllegalArgumentException("Missing match ID"))
                val eventId = UUID.fromString(call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID"))
                service.deleteEvent(matchId, eventId, actorId, actorRole, ownerL1Id)
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }
        }
    }
}
