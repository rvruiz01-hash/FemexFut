package com.femexfut.routes

import com.femexfut.config.NotFoundException
import com.femexfut.middleware.canSeeTournament
import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.getUserId
import com.femexfut.middleware.requireFullAdmin
import com.femexfut.models.ApiResponse
import com.femexfut.services.FixtureService
import com.femexfut.services.GenerateFixturesRequest
import com.femexfut.services.GenerateFixturesResponse
import java.util.UUID
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.fixtureRoutes(fixtureService: FixtureService) {
    authenticate("auth-jwt") {
        route("/tournaments/{tournamentId}") {
            post("/generate-fixtures") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val userId = call.getUserId()
                val tournamentId = call.parameters["tournamentId"]
                    ?: throw IllegalArgumentException("Tournament ID required")
                val request = call.receive<GenerateFixturesRequest>()

                val matches = fixtureService.generateFixtures(
                    tournamentId = tournamentId,
                    ownerL1Id = ownerL1Id.toString(),
                    userId = userId.toString(),
                    doubleRound = request.doubleRound,
                    startersOverride = request.startersPerTeam,
                    substitutionsOverride = request.substitutions,
                    periodOverride = request.periodMinutes,
                    substitutesCountOverride = request.substitutesCount,
                    requiresBackupGoalkeeperOverride = request.requiresBackupGoalkeeper,
                    minStaffCountOverride = request.minStaffCount
                )

                // Response tipado para que el cliente KMP pueda deserializar.
                // (Antes era un mapOf<String, Any> que kotlinx.serialization no soporta.)
                call.respond(
                    HttpStatusCode.Created,
                    ApiResponse(
                        success = true,
                        data = GenerateFixturesResponse(matchesCreated = matches.size, matches = matches)
                    )
                )
            }

            get("/standings") {
                val ownerL1Id = call.getOwnerL1Id()
                val tournamentId = call.parameters["tournamentId"]
                    ?: throw IllegalArgumentException("Tournament ID required")

                // Scope por rol: DT/VISOR sólo ven standings de torneos visibles.
                if (!call.canSeeTournament(UUID.fromString(tournamentId), ownerL1Id)) {
                    throw NotFoundException("Tournament not found")
                }

                val standings = fixtureService.getStandings(tournamentId, ownerL1Id.toString())

                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = standings))
            }
        }
    }
}
