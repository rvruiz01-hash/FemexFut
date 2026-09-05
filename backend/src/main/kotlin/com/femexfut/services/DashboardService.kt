package com.femexfut.services

import com.femexfut.models.*
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
data class DashboardStats(
    val teams: Long,
    val players: Long,
    val tournaments: Long,
    val matches: Long
)

@Serializable
data class DashboardMatchSummary(
    val id: String,
    val matchDate: String,
    val matchday: Int?,
    val tournamentName: String,
    val homeTeamName: String,
    val awayTeamName: String,
    val homeScore: Int,
    val awayScore: Int,
    val status: String
)

@Serializable
data class TopScorer(
    val playerId: String,
    val playerName: String,
    val teamName: String,
    val goals: Int
)

@Serializable
data class DashboardAlert(
    val type: String,    // "TEAMS_WITHOUT_DT" | "MATCHES_WITHOUT_REFEREE"
    val message: String,
    val count: Int
)

@Serializable
data class DashboardOverview(
    val stats: DashboardStats,
    val upcomingMatches: List<DashboardMatchSummary>,
    val recentResults: List<DashboardMatchSummary>,
    val topScorers: List<TopScorer>,
    val alerts: List<DashboardAlert>
)

class DashboardService(
    private val teamService: TeamService,
    private val playerService: PlayerService,
    private val tournamentService: TournamentService,
    private val matchService: MatchService
) {
    fun getStats(ownerL1Id: UUID): DashboardStats {
        return DashboardStats(
            teams = teamService.getTeamCount(ownerL1Id),
            players = playerService.getPlayerCount(ownerL1Id),
            tournaments = tournamentService.getTournamentCount(ownerL1Id),
            matches = matchService.getMatchCount(ownerL1Id)
        )
    }

    fun getOverview(ownerL1Id: UUID): DashboardOverview = transaction {
        val stats = DashboardStats(
            teams = teamService.getTeamCount(ownerL1Id),
            players = playerService.getPlayerCount(ownerL1Id),
            tournaments = tournamentService.getTournamentCount(ownerL1Id),
            matches = matchService.getMatchCount(ownerL1Id)
        )

        val now = OffsetDateTime.now()
        val HomeTeams = Teams.alias("home_teams")
        val AwayTeams = Teams.alias("away_teams")

        val upcomingMatches = Matches
            .join(HomeTeams, JoinType.LEFT, Matches.homeTeamId, HomeTeams[Teams.id])
            .join(AwayTeams, JoinType.LEFT, Matches.awayTeamId, AwayTeams[Teams.id])
            .join(Tournaments, JoinType.LEFT, Matches.tournamentId, Tournaments.id)
            .selectAll()
            .where {
                (Matches.ownerL1Id eq ownerL1Id) and
                (Matches.isDeleted eq false) and
                (Matches.status eq "SCHEDULED") and
                (Matches.matchDate greaterEq now)
            }
            .orderBy(Matches.matchDate, SortOrder.ASC)
            .limit(5)
            .map { it.toDashboardMatchSummary(HomeTeams, AwayTeams) }

        val recentResults = Matches
            .join(HomeTeams, JoinType.LEFT, Matches.homeTeamId, HomeTeams[Teams.id])
            .join(AwayTeams, JoinType.LEFT, Matches.awayTeamId, AwayTeams[Teams.id])
            .join(Tournaments, JoinType.LEFT, Matches.tournamentId, Tournaments.id)
            .selectAll()
            .where {
                (Matches.ownerL1Id eq ownerL1Id) and
                (Matches.isDeleted eq false) and
                (Matches.status eq "FINISHED")
            }
            .orderBy(Matches.matchDate, SortOrder.DESC)
            .limit(5)
            .map { it.toDashboardMatchSummary(HomeTeams, AwayTeams) }

        // Top scorers via raw SQL
        val topScorers = mutableListOf<TopScorer>()
        val scorersSql = """
            SELECT p.id::text AS player_id, p.name AS player_name, t.name AS team_name, COUNT(*) AS goals
            FROM match_events e
            JOIN matches m ON e.match_id = m.id
            JOIN players p ON e.player_id = p.id
            JOIN teams t ON p.team_id = t.id
            WHERE e.type = 'GOAL' AND m.owner_l1_id = '$ownerL1Id'
              AND e.is_deleted = false AND m.is_deleted = false AND p.is_deleted = false
            GROUP BY p.id, p.name, t.name
            ORDER BY goals DESC
            LIMIT 5
        """.trimIndent()
        exec(scorersSql) { rs ->
            while (rs.next()) {
                topScorers.add(
                    TopScorer(
                        playerId = rs.getString("player_id"),
                        playerName = rs.getString("player_name"),
                        teamName = rs.getString("team_name"),
                        goals = rs.getInt("goals")
                    )
                )
            }
        }

        // Alerts
        val alerts = mutableListOf<DashboardAlert>()

        // Equipos sin DT
        val teamsWithoutDtCount = Teams.selectAll().where {
            (Teams.ownerL1Id eq ownerL1Id) and
            (Teams.isDeleted eq false) and
            (Teams.id notInSubQuery DtTeams.select(DtTeams.teamId))
        }.count()
        if (teamsWithoutDtCount > 0) {
            alerts.add(
                DashboardAlert(
                    type = "TEAMS_WITHOUT_DT",
                    message = if (teamsWithoutDtCount == 1L)
                        "1 equipo sin DT asignado"
                    else
                        "$teamsWithoutDtCount equipos sin DT asignado",
                    count = teamsWithoutDtCount.toInt()
                )
            )
        }

        // Partidos próximos sin árbitro (próximos 14 días)
        val twoWeeks = now.plusDays(14)
        val matchesWithoutRefCount = Matches.selectAll().where {
            (Matches.ownerL1Id eq ownerL1Id) and
            (Matches.isDeleted eq false) and
            (Matches.status eq "SCHEDULED") and
            (Matches.matchDate greaterEq now) and
            (Matches.matchDate lessEq twoWeeks) and
            (Matches.id notInSubQuery MatchReferees.select(MatchReferees.matchId))
        }.count()
        if (matchesWithoutRefCount > 0) {
            alerts.add(
                DashboardAlert(
                    type = "MATCHES_WITHOUT_REFEREE",
                    message = if (matchesWithoutRefCount == 1L)
                        "1 partido próximo sin árbitro asignado"
                    else
                        "$matchesWithoutRefCount partidos próximos sin árbitro asignado",
                    count = matchesWithoutRefCount.toInt()
                )
            )
        }

        DashboardOverview(
            stats = stats,
            upcomingMatches = upcomingMatches,
            recentResults = recentResults,
            topScorers = topScorers,
            alerts = alerts
        )
    }
}

private fun ResultRow.toDashboardMatchSummary(
    homeAlias: Alias<Teams>,
    awayAlias: Alias<Teams>
) = DashboardMatchSummary(
    id = this[Matches.id].toString(),
    matchDate = this[Matches.matchDate].toString(),
    matchday = this[Matches.matchday],
    tournamentName = this.getOrNull(Tournaments.name) ?: "",
    homeTeamName = this.getOrNull(homeAlias[Teams.name]) ?: "",
    awayTeamName = this.getOrNull(awayAlias[Teams.name]) ?: "",
    homeScore = this[Matches.homeScore],
    awayScore = this[Matches.awayScore],
    status = this[Matches.status]
)
