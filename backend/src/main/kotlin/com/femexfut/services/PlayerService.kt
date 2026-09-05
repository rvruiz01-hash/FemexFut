package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

class PlayerService {

    fun getPlayers(ownerL1Id: UUID, teamId: UUID? = null): List<PlayerResponse> = transaction {
        val query = Players.selectAll().where {
            (Players.ownerL1Id eq ownerL1Id) and (Players.isDeleted eq false)
        }
        if (teamId != null) {
            query.andWhere { Players.teamId eq teamId }
        }
        query.orderBy(Players.name).map { it.toPlayerResponse() }
    }

    fun getPlayerById(id: UUID, ownerL1Id: UUID): PlayerResponse = transaction {
        Players.selectAll()
            .where { (Players.id eq id) and (Players.ownerL1Id eq ownerL1Id) and (Players.isDeleted eq false) }
            .firstOrNull()?.toPlayerResponse()
            ?: throw NotFoundException("Jugador no encontrado")
    }

    fun getPlayerCount(ownerL1Id: UUID): Long = transaction {
        Players.selectAll()
            .where { (Players.ownerL1Id eq ownerL1Id) and (Players.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(ownerL1Id: UUID, version: Long): List<PlayerResponse> = transaction {
        Players.selectAll()
            .where { (Players.ownerL1Id eq ownerL1Id) and (Players.syncVersion greater version) }
            .map { it.toPlayerResponse() }
    }
}

private fun ResultRow.toPlayerResponse(): PlayerResponse {
    return PlayerResponse(
        id = this[Players.id].toString(),
        ownerL1Id = this[Players.ownerL1Id].toString(),
        teamId = this[Players.teamId].toString(),
        name = this[Players.name],
        jerseyNumber = this[Players.jerseyNumber],
        position = this[Players.position],
        birthDate = this[Players.birthDate]?.toString(),
        photoUrl = this[Players.photoUrl],
        curp = this[Players.curp],
        syncVersion = this[Players.syncVersion]
    )
}
