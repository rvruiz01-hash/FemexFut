package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class TeamService {

    fun getTeams(ownerL1Id: UUID): List<TeamResponse> = transaction {
        Teams.selectAll()
            .where { (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
            .orderBy(Teams.name)
            .map { it.toTeamResponse() }
    }

    fun getTeamById(id: UUID, ownerL1Id: UUID): TeamResponse = transaction {
        Teams.selectAll()
            .where { (Teams.id eq id) and (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
            .firstOrNull()?.toTeamResponse()
            ?: throw NotFoundException("Equipo no encontrado")
    }

    fun createTeam(request: TeamRequest, ownerL1Id: UUID, userId: UUID): TeamResponse = transaction {
        val now = OffsetDateTime.now()
        val id = UUID.randomUUID()

        Teams.insert {
            it[Teams.id] = id
            it[Teams.ownerL1Id] = ownerL1Id
            it[tournamentId] = UUID.fromString(request.tournamentId)
            it[name] = request.name
            it[shortName] = request.shortName
            it[logoUrl] = request.logoUrl
            it[colors] = request.colors ?: "{}"
            it[createdAt] = now
            it[updatedAt] = now
            it[syncVersion] = 1
            it[lastModifiedAt] = now
            it[createdBy] = userId
            it[lastModifiedBy] = userId
            it[isDeleted] = false
        }

        getTeamById(id, ownerL1Id)
    }

    fun getTeamCount(ownerL1Id: UUID): Long = transaction {
        Teams.selectAll()
            .where { (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(ownerL1Id: UUID, version: Long): List<TeamResponse> = transaction {
        Teams.selectAll()
            .where { (Teams.ownerL1Id eq ownerL1Id) and (Teams.syncVersion greater version) }
            .map { it.toTeamResponse() }
    }
}

private fun ResultRow.toTeamResponse(): TeamResponse {
    return TeamResponse(
        id = this[Teams.id].toString(),
        ownerL1Id = this[Teams.ownerL1Id].toString(),
        tournamentId = this[Teams.tournamentId].toString(),
        name = this[Teams.name],
        shortName = this[Teams.shortName],
        logoUrl = this[Teams.logoUrl],
        colors = this[Teams.colors],
        syncVersion = this[Teams.syncVersion]
    )
}
