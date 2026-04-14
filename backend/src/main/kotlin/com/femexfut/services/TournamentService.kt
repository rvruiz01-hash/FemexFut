package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class TournamentService {

    fun getTournaments(tenantId: UUID): List<TournamentResponse> = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false) }
            .orderBy(Tournaments.startDate, SortOrder.DESC)
            .map { it.toTournamentResponse() }
    }

    fun getTournamentCount(tenantId: UUID): Long = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.tenantId eq tenantId) and (Tournaments.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: UUID, version: Long): List<TournamentResponse> = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.tenantId eq tenantId) and (Tournaments.syncVersion greater version) }
            .map { it.toTournamentResponse() }
    }
}

private fun ResultRow.toTournamentResponse(): TournamentResponse {
    return TournamentResponse(
        id = this[Tournaments.id].toString(),
        tenantId = this[Tournaments.tenantId].toString(),
        name = this[Tournaments.name],
        format = this[Tournaments.format],
        status = this[Tournaments.status],
        seasonId = this[Tournaments.seasonId]?.toString(),
        startDate = this[Tournaments.startDate]?.toString(),
        endDate = this[Tournaments.endDate]?.toString(),
        rules = this[Tournaments.rules],
        syncVersion = this[Tournaments.syncVersion]
    )
}
