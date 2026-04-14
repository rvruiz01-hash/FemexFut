package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class MatchService {

    fun getMatches(tenantId: UUID, tournamentId: UUID? = null, matchday: Int? = null): List<MatchResponse> = transaction {
        val query = Matches.selectAll().where {
            (Matches.tenantId eq tenantId) and (Matches.isDeleted eq false)
        }
        if (tournamentId != null) {
            query.andWhere { Matches.tournamentId eq tournamentId }
        }
        if (matchday != null) {
            query.andWhere { Matches.matchday eq matchday }
        }
        query.orderBy(Matches.matchDate, SortOrder.DESC).map { it.toMatchResponse() }
    }

    fun getMatchCount(tenantId: UUID): Long = transaction {
        Matches.selectAll()
            .where { (Matches.tenantId eq tenantId) and (Matches.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: UUID, version: Long): List<MatchResponse> = transaction {
        Matches.selectAll()
            .where { (Matches.tenantId eq tenantId) and (Matches.syncVersion greater version) }
            .map { it.toMatchResponse() }
    }
}

private fun ResultRow.toMatchResponse(): MatchResponse {
    return MatchResponse(
        id = this[Matches.id].toString(),
        tenantId = this[Matches.tenantId].toString(),
        tournamentId = this[Matches.tournamentId].toString(),
        homeTeamId = this[Matches.homeTeamId].toString(),
        awayTeamId = this[Matches.awayTeamId].toString(),
        refereeId = this[Matches.refereeId]?.toString(),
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
