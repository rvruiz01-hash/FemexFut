package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.DTOs.*
import com.femexfut.models.Tables.Teams
import com.femexfut.models.Tables.Users
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

class TeamService {

    fun getTeams(tenantId: String): List<TeamResponse> = transaction {
        Teams.selectAll()
            .where { (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
            .orderBy(Teams.name)
            .map { it.toTeamResponse() }
    }

    fun getTeamById(id: String, tenantId: String): TeamResponse = transaction {
        Teams.selectAll()
            .where { (Teams.id eq id) and (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
            .firstOrNull()?.toTeamResponse()
            ?: throw NotFoundException("Equipo no encontrado")
    }

    fun createTeam(request: TeamRequest, tenantId: String, userId: String): TeamResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        val id = UUID.randomUUID().toString()

        Teams.insert {
            it[Teams.id] = id
            it[Teams.tenantId] = tenantId
            it[name] = request.name
            it[shortName] = request.shortName
            it[logoUrl] = request.logoUrl
            it[colors] = request.colors ?: "{}"
            it[delegateId] = request.delegateId
            it[isActive] = true
            it[createdAt] = now
            it[updatedAt] = now
            it[syncVersion] = 1
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
            it[isDeleted] = false
        }

        getTeamById(id, tenantId)
    }

    fun updateTeam(id: String, request: TeamRequest, tenantId: String, userId: String): TeamResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Teams.update({
            (Teams.id eq id) and (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false)
        }) {
            it[name] = request.name
            it[shortName] = request.shortName
            it[logoUrl] = request.logoUrl
            it[colors] = request.colors ?: "{}"
            it[delegateId] = request.delegateId
            it[updatedAt] = now
            it[syncVersion] = SqlExpressionBuilder.run { Teams.syncVersion + 1 }
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
        }

        if (updated == 0) throw NotFoundException("Equipo no encontrado")
        getTeamById(id, tenantId)
    }

    fun deleteTeam(id: String, tenantId: String): Boolean = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Teams.update({
            (Teams.id eq id) and (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false)
        }) {
            it[isDeleted] = true
            it[updatedAt] = now
            it[lastModifiedAt] = now
        }

        updated > 0
    }

    fun getTeamCount(tenantId: String): Long = transaction {
        Teams.selectAll()
            .where { (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: String, version: Long): List<TeamResponse> = transaction {
        Teams.selectAll()
            .where { (Teams.tenantId eq tenantId) and (Teams.syncVersion greater version) }
            .map { it.toTeamResponse() }
    }
}

private fun ResultRow.toTeamResponse(): TeamResponse {
    return TeamResponse(
        id = this[Teams.id],
        tenantId = this[Teams.tenantId],
        name = this[Teams.name],
        shortName = this[Teams.shortName],
        logoUrl = this[Teams.logoUrl],
        colors = this[Teams.colors],
        delegateId = this[Teams.delegateId],
        isActive = this[Teams.isActive],
        syncVersion = this[Teams.syncVersion]
    )
}
