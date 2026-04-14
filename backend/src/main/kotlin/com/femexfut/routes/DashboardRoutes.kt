package com.femexfut.routes

import com.femexfut.middleware.getTenantId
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
                val tenantId = call.getTenantId()
                val stats = dashboardService.getStats(tenantId)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = stats))
            }
        }
    }
}
