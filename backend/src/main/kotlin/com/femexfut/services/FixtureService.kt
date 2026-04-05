package com.femexfut.services

import com.femexfut.models.*
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
data class GenerateFixturesRequest(
    val tournamentId: String,
    val doubleRound: Boolean = true
)

@Serializable
data class StandingRow(
    val teamId: String,
    val teamName: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val goalDifference: Int,
    val points: Int,
    val position: Int
)

class FixtureService {

    /**
     * Generate round-robin fixtures for a tournament.
     * Creates Match rows in the database.
     */
    fun generateFixtures(tournamentId: String, tenantId: String, userId: String, doubleRound: Boolean = true): List<MatchResponse> = transaction {
        val tid = UUID.fromString(tenantId)
        val tourId = UUID.fromString(tournamentId)
        val now = OffsetDateTime.now()

        // Get teams enrolled in this tournament (from tournament_teams junction or all active teams)
        // For now, get all active teams for the tenant
        val teamIds = Teams.selectAll().where {
            (Teams.tenantId eq tid) and (Teams.isDeleted eq false) and (Teams.isActive eq true)
        }.map { it[Teams.id] }

        require(teamIds.size >= 2) { "Se necesitan al menos 2 equipos para generar jornadas" }

        // Generate round-robin using circle method
        val teams = teamIds.toMutableList()
        val hasBye = teams.size % 2 != 0
        if (hasBye) teams.add(UUID.fromString("00000000-0000-0000-0000-000000000000")) // BYE

        val n = teams.size
        val totalRounds = n - 1
        val fixtures = mutableListOf<Triple<Int, UUID, UUID>>() // matchday, home, away

        val rotating = teams.subList(1, n).toMutableList()

        for (round in 0 until totalRounds) {
            val matchday = round + 1
            val currentOrder = mutableListOf(teams[0])
            currentOrder.addAll(rotating)

            for (i in 0 until n / 2) {
                val home = currentOrder[i]
                val away = currentOrder[n - 1 - i]
                val bye = UUID.fromString("00000000-0000-0000-0000-000000000000")
                if (home == bye || away == bye) continue

                if (round % 2 == 0) {
                    fixtures.add(Triple(matchday, home, away))
                } else {
                    fixtures.add(Triple(matchday, away, home))
                }
            }

            val last = rotating.removeLast()
            rotating.add(0, last)
        }

        // Second round (vuelta)
        if (doubleRound) {
            val secondRound = fixtures.map { (md, home, away) ->
                Triple(md + totalRounds, away, home)
            }
            fixtures.addAll(secondRound)
        }

        // Insert all matches into database
        val createdMatches = fixtures.map { (matchday, homeId, awayId) ->
            val matchId = UUID.randomUUID()
            Matches.insert {
                it[id] = matchId
                it[Matches.tenantId] = tid
                it[Matches.tournamentId] = tourId
                it[homeTeamId] = homeId
                it[awayTeamId] = awayId
                it[matchDate] = now
                it[homeScore] = 0
                it[awayScore] = 0
                it[status] = "SCHEDULED"
                it[Matches.matchday] = matchday
                it[createdAt] = now
                it[updatedAt] = now
                it[syncVersion] = 1
                it[lastModifiedAt] = now
                it[lastModifiedBy] = UUID.fromString(userId)
                it[isDeleted] = false
            }

            MatchResponse(
                id = matchId.toString(),
                tenantId = tenantId,
                tournamentId = tournamentId,
                homeTeamId = homeId.toString(),
                awayTeamId = awayId.toString(),
                refereeId = null,
                venueId = null,
                matchDate = now.toString(),
                homeScore = 0,
                awayScore = 0,
                status = "SCHEDULED",
                matchday = matchday,
                syncVersion = 1
            )
        }

        // Update tournament status to ACTIVE
        Tournaments.update({ Tournaments.id eq tourId }) {
            it[status] = "ACTIVE"
            it[updatedAt] = now
        }

        createdMatches
    }

    /**
     * Calculate standings for a tournament from its finished matches.
     */
    fun getStandings(tournamentId: String, tenantId: String): List<StandingRow> = transaction {
        val tid = UUID.fromString(tenantId)
        val tourId = UUID.fromString(tournamentId)

        // Get all finished matches for this tournament
        val matches = Matches.selectAll().where {
            (Matches.tournamentId eq tourId) and
            (Matches.tenantId eq tid) and
            (Matches.status eq "FINISHED") and
            (Matches.isDeleted eq false)
        }.toList()

        // Get team names
        val teamNameMap = Teams.selectAll().where {
            (Teams.tenantId eq tid) and (Teams.isDeleted eq false)
        }.associate { it[Teams.id].toString() to it[Teams.name] }

        // Calculate standings
        val standingsMap = mutableMapOf<String, MutableStandingData>()

        for (row in matches) {
            val homeId = row[Matches.homeTeamId].toString()
            val awayId = row[Matches.awayTeamId].toString()
            val homeScore = row[Matches.homeScore]
            val awayScore = row[Matches.awayScore]

            val home = standingsMap.getOrPut(homeId) { MutableStandingData() }
            val away = standingsMap.getOrPut(awayId) { MutableStandingData() }

            home.played++
            away.played++
            home.goalsFor += homeScore
            home.goalsAgainst += awayScore
            away.goalsFor += awayScore
            away.goalsAgainst += homeScore

            when {
                homeScore > awayScore -> { home.won++; home.points += 3; away.lost++ }
                homeScore < awayScore -> { away.won++; away.points += 3; home.lost++ }
                else -> { home.drawn++; away.drawn++; home.points += 1; away.points += 1 }
            }
        }

        // Sort and assign positions
        val sorted = standingsMap.entries.sortedWith(
            compareByDescending<Map.Entry<String, MutableStandingData>> { it.value.points }
                .thenByDescending { it.value.goalsFor - it.value.goalsAgainst }
                .thenByDescending { it.value.goalsFor }
                .thenBy { teamNameMap[it.key] ?: it.key }
        )

        sorted.mapIndexed { index, (teamId, data) ->
            StandingRow(
                teamId = teamId,
                teamName = teamNameMap[teamId] ?: teamId,
                played = data.played,
                won = data.won,
                drawn = data.drawn,
                lost = data.lost,
                goalsFor = data.goalsFor,
                goalsAgainst = data.goalsAgainst,
                goalDifference = data.goalsFor - data.goalsAgainst,
                points = data.points,
                position = index + 1
            )
        }
    }

    private class MutableStandingData {
        var played = 0; var won = 0; var drawn = 0; var lost = 0
        var goalsFor = 0; var goalsAgainst = 0; var points = 0
    }
}
