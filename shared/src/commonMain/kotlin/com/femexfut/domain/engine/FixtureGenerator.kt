package com.femexfut.domain.engine

import com.femexfut.domain.entities.TournamentFormat

/**
 * Generates match fixtures for different tournament formats.
 * Each fixture is a pair of (homeTeamId, awayTeamId) grouped by matchday.
 */
data class Fixture(
    val matchday: Int,
    val homeTeamId: String,
    val awayTeamId: String
)

object FixtureGenerator {

    /**
     * Main entry point. Generates fixtures based on tournament format.
     */
    fun generate(
        teamIds: List<String>,
        format: TournamentFormat,
        doubleRound: Boolean = true  // ida y vuelta
    ): List<Fixture> {
        require(teamIds.size >= 2) { "Se necesitan al menos 2 equipos" }

        return when (format) {
            TournamentFormat.LEAGUE -> generateRoundRobin(teamIds, doubleRound)
            TournamentFormat.KNOCKOUT -> generateKnockout(teamIds)
            TournamentFormat.GROUP_STAGE -> generateRoundRobin(teamIds, doubleRound) // groups handled externally
        }
    }

    /**
     * Round-robin: every team plays every other team.
     * Uses the "circle method" algorithm for balanced scheduling.
     *
     * For N teams (if odd, add a BYE):
     * - Fix team[0] in position 0
     * - Rotate remaining teams through positions 1..N-1
     * - Each rotation produces one matchday
     */
    fun generateRoundRobin(teamIds: List<String>, doubleRound: Boolean): List<Fixture> {
        val teams = teamIds.toMutableList()

        // If odd number of teams, add a BYE placeholder
        val hasBye = teams.size % 2 != 0
        if (hasBye) teams.add("BYE")

        val n = teams.size
        val totalRounds = n - 1
        val fixtures = mutableListOf<Fixture>()

        // Circle method: fix first team, rotate the rest
        val rotating = teams.subList(1, n).toMutableList()

        for (round in 0 until totalRounds) {
            val matchday = round + 1
            val currentOrder = mutableListOf(teams[0])
            currentOrder.addAll(rotating)

            // Pair teams: first with last, second with second-to-last, etc.
            for (i in 0 until n / 2) {
                val home = currentOrder[i]
                val away = currentOrder[n - 1 - i]

                // Skip BYE matches
                if (home == "BYE" || away == "BYE") continue

                // Alternate home/away for fairness
                if (round % 2 == 0) {
                    fixtures.add(Fixture(matchday, home, away))
                } else {
                    fixtures.add(Fixture(matchday, away, home))
                }
            }

            // Rotate: move last element to position 0 of rotating list
            val last = rotating.removeLast()
            rotating.add(0, last)
        }

        // Second round (vuelta): swap home/away, offset matchdays
        if (doubleRound) {
            val secondRound = fixtures.map { fixture ->
                Fixture(
                    matchday = fixture.matchday + totalRounds,
                    homeTeamId = fixture.awayTeamId,
                    awayTeamId = fixture.homeTeamId
                )
            }
            return fixtures + secondRound
        }

        return fixtures
    }

    /**
     * Single-elimination knockout bracket.
     * Seeds teams by list order (1 vs last, 2 vs second-to-last, etc.)
     * Only generates the first round; subsequent rounds are generated as matches finish.
     */
    fun generateKnockout(teamIds: List<String>): List<Fixture> {
        // Pad to next power of 2 for proper bracket
        val bracketSize = nextPowerOf2(teamIds.size)
        val paddedTeams = teamIds.toMutableList()
        while (paddedTeams.size < bracketSize) {
            paddedTeams.add("BYE")
        }

        val fixtures = mutableListOf<Fixture>()

        // Seed: 1 vs N, 2 vs N-1, etc.
        for (i in 0 until bracketSize / 2) {
            val home = paddedTeams[i]
            val away = paddedTeams[bracketSize - 1 - i]

            if (home == "BYE" || away == "BYE") continue

            fixtures.add(Fixture(matchday = 1, homeTeamId = home, awayTeamId = away))
        }

        return fixtures
    }

    /**
     * Generates the next round of a knockout tournament
     * based on winners of previous round matches.
     */
    fun generateNextKnockoutRound(
        winnerIds: List<String>,
        currentRound: Int
    ): List<Fixture> {
        require(winnerIds.size >= 2) { "Se necesitan al menos 2 ganadores" }

        val fixtures = mutableListOf<Fixture>()
        for (i in winnerIds.indices step 2) {
            if (i + 1 < winnerIds.size) {
                fixtures.add(Fixture(
                    matchday = currentRound + 1,
                    homeTeamId = winnerIds[i],
                    awayTeamId = winnerIds[i + 1]
                ))
            }
        }
        return fixtures
    }

    private fun nextPowerOf2(n: Int): Int {
        var power = 1
        while (power < n) power *= 2
        return power
    }
}
