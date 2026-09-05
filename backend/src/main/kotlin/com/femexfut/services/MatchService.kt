package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class MatchService {

    fun getMatches(ownerL1Id: UUID, tournamentId: UUID? = null, matchday: Int? = null): List<MatchResponse> = transaction {
        val query = Matches.selectAll().where {
            (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false)
        }
        if (tournamentId != null) {
            query.andWhere { Matches.tournamentId eq tournamentId }
        }
        if (matchday != null) {
            query.andWhere { Matches.matchday eq matchday }
        }
        query.orderBy(Matches.matchDate, SortOrder.DESC).map { it.toMatchResponse() }
    }

    fun getMatchCount(ownerL1Id: UUID): Long = transaction {
        Matches.selectAll()
            .where { (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(ownerL1Id: UUID, version: Long): List<MatchResponse> = transaction {
        Matches.selectAll()
            .where { (Matches.ownerL1Id eq ownerL1Id) and (Matches.syncVersion greater version) }
            .map { it.toMatchResponse() }
    }
}

private fun ResultRow.toMatchResponse(): MatchResponse {
    return MatchResponse(
        id = this[Matches.id].toString(),
        ownerL1Id = this[Matches.ownerL1Id].toString(),
        tournamentId = this[Matches.tournamentId].toString(),
        homeTeamId = this[Matches.homeTeamId].toString(),
        awayTeamId = this[Matches.awayTeamId].toString(),
        venueId = this[Matches.venueId]?.toString(),
        matchDate = this[Matches.matchDate].toString(),
        homeScore = this[Matches.homeScore],
        awayScore = this[Matches.awayScore],
        status = this[Matches.status],
        matchday = this[Matches.matchday],
        notes = this[Matches.notes],
        syncVersion = this[Matches.syncVersion]
    )
}
