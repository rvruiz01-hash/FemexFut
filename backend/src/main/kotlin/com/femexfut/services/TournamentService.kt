package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.DTOs.*
import com.femexfut.models.Tables.Tournaments
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

class TournamentService {

    fun getTournaments(tenantId: String): List<TournamentResponse> = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false) }
            .orderBy(Tournaments.startDate, SortOrder.DESC)
            .map { it.toTournamentResponse() }
    }

    fun getTournamentById(id: String, tenantId: String): TournamentResponse = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.id eq id) and (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false) }
            .firstOrNull()?.toTournamentResponse()
            ?: throw NotFoundException("Torneo no encontrado")
    }

    fun createTournament(request: TournamentRequest, tenantId: String, userId: String): TournamentResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        val id = UUID.randomUUID().toString()

        Tournaments.insert {
            it[Tournaments.id] = id
            it[Tournaments.tenantId] = tenantId
            it[seasonId] = request.seasonId
            it[name] = request.name
            it[format] = request.format ?: "LEAGUE"
            it[status] = "DRAFT"
            it[startDate] = request.startDate
            it[endDate] = request.endDate
            it[rules] = request.rules ?: "{}"
            it[createdAt] = now
            it[updatedAt] = now
            it[syncVersion] = 1
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
            it[isDeleted] = false
        }

        getTournamentById(id, tenantId)
    }

    fun updateTournament(id: String, request: TournamentRequest, tenantId: String, userId: String): TournamentResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Tournaments.update({
            (Tournaments.id eq id) and (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false)
        }) {
            it[name] = request.name
            it[format] = request.format ?: "LEAGUE"
            it[startDate] = request.startDate
            it[endDate] = request.endDate
            it[rules] = request.rules ?: "{}"
            it[updatedAt] = now
            it[syncVersion] = SqlExpressionBuilder.run { Tournaments.syncVersion + 1 }
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
        }

        if (updated == 0) throw NotFoundException("Torneo no encontrado")
        getTournamentById(id, tenantId)
    }

    fun updateTournamentStatus(id: String, status: String, tenantId: String): TournamentResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Tournaments.update({
            (Tournaments.id eq id) and (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false)
        }) {
            it[Tournaments.status] = status
            it[updatedAt] = now
            it[lastModifiedAt] = now
        }

        if (updated == 0) throw NotFoundException("Torneo no encontrado")
        getTournamentById(id, tenantId)
    }

    fun deleteTournament(id: String, tenantId: String): Boolean = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Tournaments.update({
            (Tournaments.id eq id) and (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false)
        }) {
            it[isDeleted] = true
            it[updatedAt] = now
            it[lastModifiedAt] = now
        }

        updated > 0
    }

    fun getTournamentCount(tenantId: String): Long = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: String, version: Long): List<TournamentResponse> = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.tenantId eq tenantId) and (Tournaments.syncVersion greater version) }
            .map { it.toTournamentResponse() }
    }
}

private fun ResultRow.toTournamentResponse(): TournamentResponse {
    return TournamentResponse(
        id = this[Tournaments.id],
        tenantId = this[Tournaments.tenantId],
        seasonId = this[Tournaments.seasonId],
        name = this[Tournaments.name],
        format = this[Tournaments.format],
        status = this[Tournaments.status],
        startDate = this[Tournaments.startDate],
        endDate = this[Tournaments.endDate],
        rules = this[Tournaments.rules],
        syncVersion = this[Tournaments.syncVersion]
    )
}
