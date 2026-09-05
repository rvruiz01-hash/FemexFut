package com.femexfut.routes

import com.femexfut.middleware.getOwnerL1Id
import com.femexfut.middleware.requireFullAdmin
import com.femexfut.models.ApiResponse
import com.femexfut.services.DashboardService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.dashboardRoutes(dashboardService: DashboardService) {
    authenticate("auth-jwt") {
        route("/dashboard") {
            get("/stats") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val stats = dashboardService.getStats(ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = stats))
            }

            get("/overview") {
                call.requireFullAdmin()
                val ownerL1Id = call.getOwnerL1Id()
                val overview = dashboardService.getOverview(ownerL1Id)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = overview))
            }
        }
    }
}
