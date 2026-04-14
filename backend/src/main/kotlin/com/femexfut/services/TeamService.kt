package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class TeamService {

    fun getTeams(tenantId: UUID): List<TeamResponse> = transaction {
        Teams.selectAll()
            .where { (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
            .orderBy(Teams.name)
            .map { it.toTeamResponse() }
    }

    fun getTeamById(id: UUID, tenantId: UUID): TeamResponse = transaction {
        Teams.selectAll()
            .where { (Teams.id eq id) and (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
            .firstOrNull()?.toTeamResponse()
            ?: throw NotFoundException("Equipo no encontrado")
    }

    fun createTeam(request: TeamRequest, tenantId: UUID, userId: UUID): TeamResponse = transaction {
        val now = OffsetDateTime.now()
        val id = UUID.randomUUID()

        Teams.insert {
            it[Teams.id] = id
            it[Teams.tenantId] = tenantId
            it[name] = request.name
            it[shortName] = request.shortName
            it[logoUrl] = request.logoUrl
            it[colors] = request.colors ?: "{}"
            it[delegateId] = request.delegateId?.let { d -> UUID.fromString(d) }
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

    fun getTeamCount(tenantId: UUID): Long = transaction {
        Teams.selectAll()
            .where { (Teams.tenantId eq tenantId) and (Teams.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: UUID, version: Long): List<TeamResponse> = transaction {
        Teams.selectAll()
            .where { (Teams.tenantId eq tenantId) and (Teams.syncVersion greater version) }
            .map { it.toTeamResponse() }
    }
}

private fun ResultRow.toTeamResponse(): TeamResponse {
    return TeamResponse(
        id = this[Teams.id].toString(),
        tenantId = this[Teams.tenantId].toString(),
        name = this[Teams.name],
        shortName = this[Teams.shortName],
        logoUrl = this[Teams.logoUrl],
        colors = this[Teams.colors],
        delegateId = this[Teams.delegateId]?.toString(),
        isActive = this[Teams.isActive],
        syncVersion = this[Teams.syncVersion]
    )
}
