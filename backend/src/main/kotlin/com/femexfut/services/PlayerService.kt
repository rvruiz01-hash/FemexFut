package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.DTOs.*
import com.femexfut.models.Tables.Players
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

class PlayerService {

    fun getPlayers(tenantId: String, teamId: String? = null): List<PlayerResponse> = transaction {
        val query = Players.selectAll().where {
            (Players.tenantId eq tenantId) and (Players.isDeleted eq false)
        }
        if (teamId != null) {
            query.andWhere { Players.teamId eq teamId }
        }
        query.orderBy(Players.name).map { it.toPlayerResponse() }
    }

    fun getPlayerById(id: String, tenantId: String): PlayerResponse = transaction {
        Players.selectAll()
            .where { (Players.id eq id) and (Players.tenantId eq tenantId) and (Players.isDeleted eq false) }
            .firstOrNull()?.toPlayerResponse()
            ?: throw NotFoundException("Jugador no encontrado")
    }

    fun createPlayer(request: PlayerRequest, tenantId: String, userId: String): PlayerResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        val id = UUID.randomUUID().toString()

        Players.insert {
            it[Players.id] = id
            it[Players.tenantId] = tenantId
            it[teamId] = request.teamId
            it[name] = request.name
            it[jerseyNumber] = request.jerseyNumber
            it[position] = request.position
            it[birthDate] = request.birthDate
            it[photoUrl] = request.photoUrl
            it[curp] = request.curp
            it[isActive] = true
            it[createdAt] = now
            it[updatedAt] = now
            it[syncVersion] = 1
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
            it[isDeleted] = false
        }

        getPlayerById(id, tenantId)
    }

    fun updatePlayer(id: String, request: PlayerRequest, tenantId: String, userId: String): PlayerResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Players.update({
            (Players.id eq id) and (Players.tenantId eq tenantId) and (Players.isDeleted eq false)
        }) {
            it[teamId] = request.teamId
            it[name] = request.name
            it[jerseyNumber] = request.jerseyNumber
            it[position] = request.position
            it[birthDate] = request.birthDate
            it[photoUrl] = request.photoUrl
            it[curp] = request.curp
            it[updatedAt] = now
            it[syncVersion] = SqlExpressionBuilder.run { Players.syncVersion + 1 }
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
        }

        if (updated == 0) throw NotFoundException("Jugador no encontrado")
        getPlayerById(id, tenantId)
    }

    fun deletePlayer(id: String, tenantId: String): Boolean = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Players.update({
            (Players.id eq id) and (Players.tenantId eq tenantId) and (Players.isDeleted eq false)
        }) {
            it[isDeleted] = true
            it[updatedAt] = now
            it[lastModifiedAt] = now
        }

        updated > 0
    }

    fun getPlayerCount(tenantId: String): Long = transaction {
        Players.selectAll()
            .where { (Players.tenantId eq tenantId) and (Players.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: String, version: Long): List<PlayerResponse> = transaction {
        Players.selectAll()
            .where { (Players.tenantId eq tenantId) and (Players.syncVersion greater version) }
            .map { it.toPlayerResponse() }
    }
}

private fun ResultRow.toPlayerResponse(): PlayerResponse {
    return PlayerResponse(
        id = this[Players.id],
        tenantId = this[Players.tenantId],
        teamId = this[Players.teamId],
        name = this[Players.name],
        jerseyNumber = this[Players.jerseyNumber],
        position = this[Players.position],
        birthDate = this[Players.birthDate],
        photoUrl = this[Players.photoUrl],
        curp = this[Players.curp],
        isActive = this[Players.isActive],
        syncVersion = this[Players.syncVersion]
    )
}
