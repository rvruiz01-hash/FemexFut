package com.femexfut.services

import com.femexfut.models.*
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
data class GenerateFixturesRequest(
    val tournamentId: String,
    val doubleRound: Boolean = true,
    // V3: si el cliente manda estos campos, override los defaults del torneo.
    // Pensado para el modal "Generar Jornadas" donde el user define los
    // 3 valores explícitamente para todos los partidos a generar.
    val startersPerTeam: Int? = null,
    val substitutions: String? = null,
    val periodMinutes: Int? = null,
    // V4: lineup format overrides para todos los partidos generados.
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean? = null,
    val minStaffCount: Int? = null
)

@Serializable
data class GenerateFixturesResponse(
    val matchesCreated: Int,
    val matches: List<MatchResponse>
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
    fun generateFixtures(
        tournamentId: String,
        ownerL1Id: String,
        userId: String,
        doubleRound: Boolean = true,
        startersOverride: Int? = null,
        substitutionsOverride: String? = null,
        periodOverride: Int? = null,
        substitutesCountOverride: Int? = null,
        requiresBackupGoalkeeperOverride: Boolean? = null,
        minStaffCountOverride: Int? = null
    ): List<MatchResponse> = transaction {
        val oid = UUID.fromString(ownerL1Id)
        val tourId = UUID.fromString(tournamentId)
        val now = OffsetDateTime.now()

        // V3: si el caller manda override (modal), usamos esos valores; si no,
        // caemos a los defaults configurados en el torneo.
        val tourRow = Tournaments.selectAll().where { Tournaments.id eq tourId }.firstOrNull()
            ?: throw IllegalArgumentException("Tournament not found")
        val defaultStarters = startersOverride ?: tourRow[Tournaments.startersPerTeam]
        val defaultSubs = substitutionsOverride ?: tourRow[Tournaments.substitutions]
        val defaultPeriod = periodOverride ?: tourRow[Tournaments.periodMinutes]
        // V4
        val defaultSubsCount = substitutesCountOverride ?: tourRow[Tournaments.substitutesCount]
        val defaultReqBackupGk = requiresBackupGoalkeeperOverride ?: tourRow[Tournaments.requiresBackupGoalkeeper]
        val defaultMinStaff = minStaffCountOverride ?: tourRow[Tournaments.minStaffCount]

        // Un team pertenece a UN torneo (Teams.tournament_id), ya no hay tabla
        // tournament_teams. Filtramos equipos por ese FK.
        val teamIds = Teams.selectAll().where {
            (Teams.ownerL1Id eq oid) and (Teams.tournamentId eq tourId) and (Teams.isDeleted eq false)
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
                it[Matches.ownerL1Id] = oid
                it[Matches.tournamentId] = tourId
                it[homeTeamId] = homeId
                it[awayTeamId] = awayId
                it[matchDate] = now
                it[homeScore] = 0
                it[awayScore] = 0
                it[status] = "SCHEDULED"
                it[Matches.matchday] = matchday
                // V3: heredar defaults del torneo.
                it[Matches.startersPerTeam] = defaultStarters
                it[Matches.substitutions] = defaultSubs
                it[Matches.periodMinutes] = defaultPeriod
                it[Matches.substitutesCount] = defaultSubsCount
                it[Matches.requiresBackupGoalkeeper] = defaultReqBackupGk
                it[Matches.minStaffCount] = defaultMinStaff
                it[createdAt] = now
                it[updatedAt] = now
                it[syncVersion] = 1
                it[lastModifiedAt] = now
                it[createdBy] = UUID.fromString(userId)
                it[lastModifiedBy] = UUID.fromString(userId)
                it[isDeleted] = false
            }

            // V6: cédula arbitral PENDING para cada match generado.
            MatchRefereeSheets.insert {
                it[MatchRefereeSheets.matchId] = matchId
                it[status] = "PENDING"
                it[createdAt] = now
                it[updatedAt] = now
                it[lastModifiedAt] = now
                it[createdBy] = UUID.fromString(userId)
                it[lastModifiedBy] = UUID.fromString(userId)
            }

            MatchResponse(
                id = matchId.toString(),
                ownerL1Id = ownerL1Id,
                tournamentId = tournamentId,
                homeTeamId = homeId.toString(),
                awayTeamId = awayId.toString(),
                venueId = null,
                matchDate = now.toString(),
                homeScore = 0,
                awayScore = 0,
                status = "SCHEDULED",
                matchday = matchday,
                syncVersion = 1,
                startersPerTeam = defaultStarters,
                substitutions = defaultSubs,
                periodMinutes = defaultPeriod,
                substitutesCount = defaultSubsCount,
                requiresBackupGoalkeeper = defaultReqBackupGk,
                minStaffCount = defaultMinStaff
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
    fun getStandings(tournamentId: String, ownerL1Id: String): List<StandingRow> = transaction {
        val oid = UUID.fromString(ownerL1Id)
        val tourId = UUID.fromString(tournamentId)

        val matches = Matches.selectAll().where {
            (Matches.tournamentId eq tourId) and
            (Matches.ownerL1Id eq oid) and
            (Matches.status eq "FINISHED") and
            (Matches.isDeleted eq false)
        }.toList()

        val teamNameMap = Teams.selectAll().where {
            (Teams.ownerL1Id eq oid) and (Teams.isDeleted eq false)
        }.associate { it[Teams.id].toString() to it[Teams.name] }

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
