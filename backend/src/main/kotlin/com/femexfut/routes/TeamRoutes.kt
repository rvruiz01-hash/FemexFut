package com.femexfut.routes

import com.femexfut.config.NotFoundException
import com.femexfut.middleware.*
import com.femexfut.models.*
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

fun Route.teamRoutes() {
    authenticate("auth-jwt") {
        route("/teams") {
            get {
                val tenantId = call.getTenantId()
                val teams = transaction {
                    Teams.selectAll().where { (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
                        .map { it.toTeamResponse() }
                }
                call.respond(ApiResponse(success = true, data = teams))
            }

            get("/{id}") {
                val tenantId = call.getTenantId()
                val teamId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing team ID"))
                val team = transaction {
                    Teams.selectAll().where { (Teams.id eq teamId) and (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
                        .firstOrNull()?.toTeamResponse() ?: throw NotFoundException("Team not found")
                }
                call.respond(ApiResponse(success = true, data = team))
            }

            post {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val request = call.receive<TeamRequest>()
                val now = OffsetDateTime.now()

                val team = transaction {
                    val teamId = Teams.insert {
                        it[Teams.tenantId] = tenantId
                        it[name] = request.name
                        it[shortName] = request.shortName
                        it[logoUrl] = request.logoUrl
                        it[colors] = request.colors ?: "{}"
                        it[delegateId] = request.delegateId?.let { d -> UUID.fromString(d) }
                        it[createdAt] = now
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                    } get Teams.id

                    Teams.selectAll().where { Teams.id eq teamId }.first().toTeamResponse()
                }
                call.respond(HttpStatusCode.Created, ApiResponse(success = true, data = team))
            }

            delete("/{id}") {
                val tenantId = call.getTenantId()
                val teamId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing team ID"))
                val now = OffsetDateTime.now()
                transaction {
                    val updated = Teams.update({ (Teams.id eq teamId) and (Teams.tenantId eq tenantId) }) {
                        it[isDeleted] = true
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                    }
                    if (updated == 0) throw NotFoundException("Team not found")
                }
                call.respond(ApiResponse(success = true, data = "Deleted"))
            }

            put("/{id}") {
                val tenantId = call.getTenantId()
                val userId = call.getUserId()
                val teamId = UUID.fromString(call.parameters["id"] ?: throw IllegalArgumentException("Missing team ID"))
                val request = call.receive<TeamRequest>()
                val now = OffsetDateTime.now()

                val team = transaction {
                    val updated = Teams.update({ (Teams.id eq teamId) and (Teams.tenantId eq tenantId) }) {
                        it[name] = request.name
                        it[shortName] = request.shortName
                        it[logoUrl] = request.logoUrl
                        it[colors] = request.colors ?: "{}"
                        it[delegateId] = request.delegateId?.let { d -> UUID.fromString(d) }
                        it[updatedAt] = now
                        it[lastModifiedAt] = now
                        it[lastModifiedBy] = userId
                        it[syncVersion] = Teams.syncVersion + 1L
                    }
                    if (updated == 0) throw NotFoundException("Team not found")
                    Teams.selectAll().where { Teams.id eq teamId }.first().toTeamResponse()
                }
                call.respond(ApiResponse(success = true, data = team))
            }
        }
    }
}

private fun ResultRow.toTeamResponse() = TeamResponse(
    id = this[Teams.id].toString(),
    tenantId = this[Teams.tenantId].toString(),
    name = this[Teams.name],
    shortName = this[Teams.shortName],
    logoUrl = this[Teams.logoUrl],
    colors = this[Teams.colors],
    delegateId = this[Teams.delegateId]?.toString(),
    isActive = this[Teams.isActive]
)
