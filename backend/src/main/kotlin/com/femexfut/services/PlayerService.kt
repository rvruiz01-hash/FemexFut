package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

class PlayerService {

    fun getPlayers(tenantId: UUID, teamId: UUID? = null): List<PlayerResponse> = transaction {
        val query = Players.selectAll().where {
            (Players.tenantId eq tenantId) and (Players.isDeleted eq false)
        }
        if (teamId != null) {
            query.andWhere { Players.teamId eq teamId }
        }
        query.orderBy(Players.name).map { it.toPlayerResponse() }
    }

    fun getPlayerById(id: UUID, tenantId: UUID): PlayerResponse = transaction {
        Players.selectAll()
            .where { (Players.id eq id) and (Players.tenantId eq tenantId) and (Players.isDeleted eq false) }
            .firstOrNull()?.toPlayerResponse()
            ?: throw NotFoundException("Jugador no encontrado")
    }

    fun getPlayerCount(tenantId: UUID): Long = transaction {
        Players.selectAll()
            .where { (Players.tenantId eq tenantId) and (Players.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: UUID, version: Long): List<PlayerResponse> = transaction {
        Players.selectAll()
            .where { (Players.tenantId eq tenantId) and (Players.syncVersion greater version) }
            .map { it.toPlayerResponse() }
    }
}

private fun ResultRow.toPlayerResponse(): PlayerResponse {
    return PlayerResponse(
        id = this[Players.id].toString(),
        tenantId = this[Players.tenantId].toString(),
        teamId = this[Players.teamId].toString(),
        name = this[Players.name],
        jerseyNumber = this[Players.jerseyNumber],
        position = this[Players.position],
        birthDate = this[Players.birthDate]?.toString(),
        photoUrl = this[Players.photoUrl],
        curp = this[Players.curp],
        isActive = this[Players.isActive],
        syncVersion = this[Players.syncVersion]
    )
}
