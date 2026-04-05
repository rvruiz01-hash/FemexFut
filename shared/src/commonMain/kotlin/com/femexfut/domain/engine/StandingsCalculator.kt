package com.femexfut.domain.engine

import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchStatus
import kotlinx.serialization.Serializable

/**
 * Represents a team's standing in a league table.
 * Follows Mexican football conventions:
 * - 3 points for win, 1 for draw, 0 for loss
 * - Tiebreaker: goal difference > goals scored > head-to-head > alphabetical
 */
@Serializable
data class TeamStanding(
    val teamId: String,
    val teamName: String = "",
    val played: Int = 0,
    val won: Int = 0,
    val drawn: Int = 0,
    val lost: Int = 0,
    val goalsFor: Int = 0,
    val goalsAgainst: Int = 0,
    val goalDifference: Int = 0,
    val points: Int = 0,
    val position: Int = 0,
    val form: List<String> = emptyList()  // Last 5 results: "W", "D", "L"
)

object StandingsCalculator {

    /**
     * Calculates the league standings from a list of finished matches.
     * @param matches All matches in the tournament (only FINISHED ones are counted)
     * @param teamNames Map of teamId to team name (for display and tiebreaking)
     * @return Sorted list of standings, position 1 = leader
     */
    fun calculate(
        matches: List<Match>,
        teamNames: Map<String, String> = emptyMap()
    ): List<TeamStanding> {
        val standingsMap = mutableMapOf<String, MutableStandingData>()

        // Only count finished matches
        val finishedMatches = matches.filter { it.status == MatchStatus.FINISHED }

        for (match in finishedMatches) {
            val home = standingsMap.getOrPut(match.homeTeamId) { MutableStandingData() }
            val away = standingsMap.getOrPut(match.awayTeamId) { MutableStandingData() }

            home.played++
            away.played++
            home.goalsFor += match.homeScore
            home.goalsAgainst += match.awayScore
            away.goalsFor += match.awayScore
            away.goalsAgainst += match.homeScore

            when {
                match.homeScore > match.awayScore -> {
                    home.won++
                    home.points += 3
                    away.lost++
                    home.recentResults.add("W")
                    away.recentResults.add("L")
                }
                match.homeScore < match.awayScore -> {
                    away.won++
                    away.points += 3
                    home.lost++
                    home.recentResults.add("L")
                    away.recentResults.add("W")
                }
                else -> {
                    home.drawn++
                    away.drawn++
                    home.points += 1
                    away.points += 1
                    home.recentResults.add("D")
                    away.recentResults.add("D")
                }
            }
        }

        // Convert to TeamStanding list and sort
        val standings = standingsMap.map { (teamId, data) ->
            TeamStanding(
                teamId = teamId,
                teamName = teamNames[teamId] ?: teamId,
                played = data.played,
                won = data.won,
                drawn = data.drawn,
                lost = data.lost,
                goalsFor = data.goalsFor,
                goalsAgainst = data.goalsAgainst,
                goalDifference = data.goalsFor - data.goalsAgainst,
                points = data.points,
                form = data.recentResults.takeLast(5)
            )
        }.sortedWith(
            compareByDescending<TeamStanding> { it.points }
                .thenByDescending { it.goalDifference }
                .thenByDescending { it.goalsFor }
                .thenBy { it.teamName }
        )

        // Assign positions
        return standings.mapIndexed { index, standing ->
            standing.copy(position = index + 1)
        }
    }

    /**
     * Calculate standings for a specific matchday range.
     * Useful for showing "standings after matchday X".
     */
    fun calculateUpToMatchday(
        matches: List<Match>,
        maxMatchday: Int,
        teamNames: Map<String, String> = emptyMap()
    ): List<TeamStanding> {
        val filtered = matches.filter { match ->
            match.matchday != null && match.matchday <= maxMatchday
        }
        return calculate(filtered, teamNames)
    }

    /**
     * Get the top N teams (for playoff qualification, etc.)
     */
    fun getTopTeams(standings: List<TeamStanding>, count: Int): List<TeamStanding> {
        return standings.take(count)
    }

    /**
     * Get the bottom N teams (for relegation, etc.)
     */
    fun getBottomTeams(standings: List<TeamStanding>, count: Int): List<TeamStanding> {
        return standings.takeLast(count)
    }

    private class MutableStandingData {
        var played = 0
        var won = 0
        var drawn = 0
        var lost = 0
        var goalsFor = 0
        var goalsAgainst = 0
        var points = 0
        val recentResults = mutableListOf<String>()
    }
}
