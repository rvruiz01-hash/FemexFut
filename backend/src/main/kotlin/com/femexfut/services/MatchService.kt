package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.DTOs.*
import com.femexfut.models.Tables.MatchEvents
import com.femexfut.models.Tables.Matches
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

class MatchService {

    fun getMatches(tenantId: String, tournamentId: String? = null, matchday: Int? = null): List<MatchResponse> = transaction {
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

    fun getMatchById(id: String, tenantId: String): MatchResponse = transaction {
        Matches.selectAll()
            .where { (Matches.id eq id) and (Matches.tenantId eq tenantId) and (Matches.isDeleted eq false) }
            .firstOrNull()?.toMatchResponse()
            ?: throw NotFoundException("Partido no encontrado")
    }

    fun createMatch(request: MatchRequest, tenantId: String, userId: String): MatchResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        val id = UUID.randomUUID().toString()

        Matches.insert {
            it[Matches.id] = id
            it[Matches.tenantId] = tenantId
            it[tournamentId] = request.tournamentId
            it[homeTeamId] = request.homeTeamId
            it[awayTeamId] = request.awayTeamId
            it[refereeId] = request.refereeId
            it[venueId] = request.venueId
            it[matchDate] = request.matchDate
            it[homeScore] = 0
            it[awayScore] = 0
            it[status] = "SCHEDULED"
            it[matchday] = request.matchday
            it[notes] = request.notes
            it[createdAt] = now
            it[updatedAt] = now
            it[syncVersion] = 1
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
            it[isDeleted] = false
        }

        getMatchById(id, tenantId)
    }

    fun updateMatchStatus(id: String, status: String, tenantId: String, userId: String): MatchResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)

        val updated = Matches.update({
            (Matches.id eq id) and (Matches.tenantId eq tenantId)
        }) {
            it[Matches.status] = status
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
        }

        if (updated == 0) throw NotFoundException("Partido no encontrado")
        getMatchById(id, tenantId)
    }

    fun addMatchEvent(matchId: String, request: MatchEventRequest, tenantId: String, userId: String): MatchResponse = transaction {
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        val eventId = UUID.randomUUID().toString()

        // Insert event
        MatchEvents.insert {
            it[id] = eventId
            it[MatchEvents.matchId] = matchId
            it[type] = request.type
            it[playerId] = request.playerId
            it[teamId] = request.teamId
            it[minute] = request.minute
            it[extraData] = request.extraData ?: "{}"
            it[createdAt] = now
            it[updatedAt] = now
            it[syncVersion] = 1
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
            it[isDeleted] = false
        }

        // Auto-update score for goals
        val goalTypes = listOf("GOAL", "PENALTY_SCORED")
        if (request.type in goalTypes) {
            val match = Matches.selectAll()
                .where { Matches.id eq matchId }
                .firstOrNull() ?: throw NotFoundException("Partido no encontrado")

            val isHome = request.teamId == match[Matches.homeTeamId]
            val isOwnGoal = request.type == "OWN_GOAL"

            if ((isHome && !isOwnGoal) || (!isHome && isOwnGoal)) {
                Matches.update({ Matches.id eq matchId }) {
                    it[homeScore] = match[homeScore] + 1
                    it[updatedAt] = now
                    it[lastModifiedAt] = now
                }
            } else {
                Matches.update({ Matches.id eq matchId }) {
                    it[awayScore] = match[awayScore] + 1
                    it[updatedAt] = now
                    it[lastModifiedAt] = now
                }
            }
        }

        getMatchById(matchId, tenantId)
    }

    fun getMatchEvents(matchId: String): List<MatchEventResponse> = transaction {
        MatchEvents.selectAll()
            .where { (MatchEvents.matchId eq matchId) and (MatchEvents.isDeleted eq false) }
            .orderBy(MatchEvents.minute)
            .map { it.toMatchEventResponse() }
    }

    fun getMatchCount(tenantId: String): Long = transaction {
        Matches.selectAll()
            .where { (Matches.tenantId eq tenantId) and (Matches.isDeleted eq false) }
            .count()
    }

    fun getModifiedSince(tenantId: String, version: Long): List<MatchResponse> = transaction {
        Matches.selectAll()
            .where { (Matches.tenantId eq tenantId) and (Matches.syncVersion greater version) }
            .map { it.toMatchResponse() }
    }
}

private fun ResultRow.toMatchResponse(): MatchResponse {
    return MatchResponse(
        id = this[Matches.id],
        tenantId = this[Matches.tenantId],
        tournamentId = this[Matches.tournamentId],
        homeTeamId = this[Matches.homeTeamId],
        awayTeamId = this[Matches.awayTeamId],
        refereeId = this[Matches.refereeId],
        venueId = this[Matches.venueId],
        matchDate = this[Matches.matchDate],
        homeScore = this[Matches.homeScore],
        awayScore = this[Matches.awayScore],
        status = this[Matches.status],
        matchday = this[Matches.matchday],
        notes = this[Matches.notes],
        syncVersion = this[Matches.syncVersion]
    )
}

private fun ResultRow.toMatchEventResponse(): MatchEventResponse {
    return MatchEventResponse(
        id = this[MatchEvents.id],
        matchId = this[MatchEvents.matchId],
        type = this[MatchEvents.type],
        playerId = this[MatchEvents.playerId],
        teamId = this[MatchEvents.teamId],
        minute = this[MatchEvents.minute],
        extraData = this[MatchEvents.extraData]
    )
}
