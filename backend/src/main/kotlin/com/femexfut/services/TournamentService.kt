package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class TournamentService {

    fun getTournaments(ownerL1Id: UUID): List<TournamentResponse> = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.ownerL1Id eq ownerL1Id) and (Tournaments.isDeleted eq false) }
            .orderBy(Tournaments.startDate, SortOrder.DESC)
            .map { it.toTournamentResponse() }
    }

    fun getTournamentCount(ownerL1Id: UUID): Long = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.ownerL1Id eq ownerL1Id) and (Tournaments.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(ownerL1Id: UUID, version: Long): List<TournamentResponse> = transaction {
        Tournaments.selectAll()
            .where { (Tournaments.ownerL1Id eq ownerL1Id) and (Tournaments.syncVersion greater version) }
            .map { it.toTournamentResponse() }
    }
}

private fun ResultRow.toTournamentResponse(): TournamentResponse {
    return TournamentResponse(
        id = this[Tournaments.id].toString(),
        ownerL1Id = this[Tournaments.ownerL1Id].toString(),
        name = this[Tournaments.name],
        format = this[Tournaments.format],
        status = this[Tournaments.status],
        startDate = this[Tournaments.startDate]?.toString(),
        endDate = this[Tournaments.endDate]?.toString(),
        rules = this[Tournaments.rules],
        syncVersion = this[Tournaments.syncVersion]
    )
}
