package com.femexfut.routes

import com.femexfut.middleware.getTenantId
import com.femexfut.models.ApiResponse
import com.femexfut.services.SyncOperationData
import com.femexfut.services.SyncService
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable

@Serializable
data class SyncPushBody(
    val table: String,
    val operations: List<SyncOperationData>
)

fun Route.syncRoutes(syncService: SyncService = SyncService()) {
    authenticate("auth-jwt") {
        route("/sync") {
            /**
             * GET /sync/pull?table=teams&since=0
             * Returns all rows in the table where sync_version > since,
             * filtered by the caller's tenantId from JWT.
             */
            get("/pull") {
                val tenantId = call.getTenantId()
                val table = call.request.queryParameters["table"]
                    ?: throw IllegalArgumentException("Missing 'table' parameter")
                val since = call.request.queryParameters["since"]?.toLongOrNull() ?: 0L

                val result = syncService.pullChanges(table, tenantId.toString(), since)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = result))
            }

            /**
             * POST /sync/push
             * Body: { table: "teams", operations: [...] }
             * Applies client changes, detects conflicts via version comparison.
             */
            post("/push") {
                val tenantId = call.getTenantId()
                val body = call.receive<SyncPushBody>()

                val result = syncService.pushChanges(body.table, tenantId.toString(), body.operations)
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = result))
            }

            /**
             * GET /sync/status
             * Returns the latest sync_version for each table (useful for clients
             * to know if they're behind).
             */
            get("/status") {
                val tenantId = call.getTenantId()
                val tables = listOf("teams", "players", "tournaments", "matches", "match_events")
                val versions = tables.associateWith { table ->
                    try {
                        val result = syncService.pullChanges(table, tenantId.toString(), Long.MAX_VALUE - 1)
                        result.latestVersion
                    } catch (_: Exception) { 0L }
                }
                call.respond(HttpStatusCode.OK, ApiResponse(success = true, data = versions))
            }
        }
    }
}
