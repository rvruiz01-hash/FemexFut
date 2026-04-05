package com.femexfut.routes

import com.femexfut.middleware.getTenantId
import com.femexfut.middleware.getUserId
import com.femexfut.models.ApiResponse
import com.femexfut.services.FixtureService
import com.femexfut.services.GenerateFixturesRequest
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.fixtureRoutes(fixtureService: FixtureService) {
    authenticate("auth-jwt") {
        route("/tournaments/{tournamentId}") {
            /**
             * POST /tournaments/:id/generate-fixtures
             * Generates round-robin fixtures for all teams in the tenant.
             */
            post("/generate-fixtures") {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val tournamentId = call.parameters["tournamentId"]
                    ?: throw IllegalArgumentException("Tournament ID required")
                val request = call.receive<GenerateFixturesRequest>()

                val matches = fixtureService.generateFixtures(
                    tournamentId = tournamentId,
                    tenantId = tenantId,
                    userId = userId,
                    doubleRound = request.doubleRound
                )

                call.respond(HttpStatusCode.Created, ApiResponse(
                    success = true,
                    data = mapOf(
                        "matchesCreated" to matches.size,
                        "matches" to matches
                    )
                ))
            }

            /**
             * GET /tournaments/:id/standings
             * Returns the current league table for the tournament.
             */
            get("/standings") {
                val tenantId = call.getTenantId()
                val tournamentId = call.parameters["tournamentId"]
                    ?: throw IllegalArgumentException("Tournament ID required")

                val standings = fixtureService.getStandings(tournamentId, tenantId)

                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = standings))
            }
        }
    }
}
