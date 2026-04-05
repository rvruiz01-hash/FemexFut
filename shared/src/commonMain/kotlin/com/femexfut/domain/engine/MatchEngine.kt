package com.femexfut.domain.engine

import com.femexfut.domain.entities.*

/**
 * Manages the lifecycle and scoring logic of a match.
 * Handles transitions: SCHEDULED -> LIVE -> FINISHED
 * Auto-calculates score from events.
 */
object MatchEngine {

    /**
     * Start a match (transition from SCHEDULED to LIVE)
     */
    fun startMatch(match: Match): Match {
        require(match.status == MatchStatus.SCHEDULED) {
            "Solo se pueden iniciar partidos programados (estado actual: ${match.status})"
        }
        return match.copy(status = MatchStatus.LIVE)
    }

    /**
     * Finish a match (transition from LIVE to FINISHED)
     */
    fun finishMatch(match: Match): Match {
        require(match.status == MatchStatus.LIVE) {
            "Solo se pueden finalizar partidos en vivo (estado actual: ${match.status})"
        }
        return match.copy(status = MatchStatus.FINISHED)
    }

    /**
     * Postpone a match
     */
    fun postponeMatch(match: Match): Match {
        require(match.status == MatchStatus.SCHEDULED || match.status == MatchStatus.LIVE) {
            "No se puede posponer un partido ${match.status}"
        }
        return match.copy(status = MatchStatus.POSTPONED)
    }

    /**
     * Cancel a match
     */
    fun cancelMatch(match: Match): Match {
        return match.copy(status = MatchStatus.CANCELLED)
    }

    /**
     * Calculate the current score based on all match events.
     * Handles: GOAL, OWN_GOAL, PENALTY_SCORED
     */
    fun calculateScore(match: Match, events: List<MatchEvent>): Pair<Int, Int> {
        var homeScore = 0
        var awayScore = 0

        for (event in events) {
            if (event.isDeleted) continue

            when (event.type) {
                EventType.GOAL, EventType.PENALTY_SCORED -> {
                    if (event.teamId == match.homeTeamId) {
                        homeScore++
                    } else {
                        awayScore++
                    }
                }
                EventType.OWN_GOAL -> {
                    // Own goal counts for the opposing team
                    if (event.teamId == match.homeTeamId) {
                        awayScore++
                    } else {
                        homeScore++
                    }
                }
                else -> { /* cards, subs, injuries don't affect score */ }
            }
        }

        return homeScore to awayScore
    }

    /**
     * Apply an event to a match and return the updated match with new score.
     */
    fun applyEvent(match: Match, event: MatchEvent, allEvents: List<MatchEvent>): Match {
        val updatedEvents = allEvents + event
        val (homeScore, awayScore) = calculateScore(match, updatedEvents)
        return match.copy(homeScore = homeScore, awayScore = awayScore)
    }

    /**
     * Get match statistics from events.
     */
    fun getMatchStats(match: Match, events: List<MatchEvent>): MatchStats {
        val activeEvents = events.filter { !it.isDeleted }

        val homeGoals = activeEvents.count {
            it.teamId == match.homeTeamId && it.type in listOf(EventType.GOAL, EventType.PENALTY_SCORED)
        }
        val awayGoals = activeEvents.count {
            it.teamId == match.awayTeamId && it.type in listOf(EventType.GOAL, EventType.PENALTY_SCORED)
        }
        val homeOwnGoals = activeEvents.count {
            it.teamId == match.homeTeamId && it.type == EventType.OWN_GOAL
        }
        val awayOwnGoals = activeEvents.count {
            it.teamId == match.awayTeamId && it.type == EventType.OWN_GOAL
        }

        val homeYellows = activeEvents.count {
            it.teamId == match.homeTeamId && it.type == EventType.YELLOW_CARD
        }
        val awayYellows = activeEvents.count {
            it.teamId == match.awayTeamId && it.type == EventType.YELLOW_CARD
        }
        val homeReds = activeEvents.count {
            it.teamId == match.homeTeamId && it.type in listOf(EventType.RED_CARD, EventType.SECOND_YELLOW)
        }
        val awayReds = activeEvents.count {
            it.teamId == match.awayTeamId && it.type in listOf(EventType.RED_CARD, EventType.SECOND_YELLOW)
        }

        val homeSubs = activeEvents.count {
            it.teamId == match.homeTeamId && it.type == EventType.SUBSTITUTION
        }
        val awaySubs = activeEvents.count {
            it.teamId == match.awayTeamId && it.type == EventType.SUBSTITUTION
        }

        return MatchStats(
            homeGoals = homeGoals + awayOwnGoals,
            awayGoals = awayGoals + homeOwnGoals,
            homeYellowCards = homeYellows,
            awayYellowCards = awayYellows,
            homeRedCards = homeReds,
            awayRedCards = awayReds,
            homeSubstitutions = homeSubs,
            awaySubstitutions = awaySubs,
            totalEvents = activeEvents.size
        )
    }

    /**
     * Determine match result for a specific team.
     */
    fun getResultForTeam(match: Match, teamId: String): MatchResult {
        require(match.status == MatchStatus.FINISHED) { "El partido no ha finalizado" }

        val isHome = teamId == match.homeTeamId
        val teamScore = if (isHome) match.homeScore else match.awayScore
        val opponentScore = if (isHome) match.awayScore else match.homeScore

        return when {
            teamScore > opponentScore -> MatchResult.WIN
            teamScore < opponentScore -> MatchResult.LOSS
            else -> MatchResult.DRAW
        }
    }
}

data class MatchStats(
    val homeGoals: Int,
    val awayGoals: Int,
    val homeYellowCards: Int,
    val awayYellowCards: Int,
    val homeRedCards: Int,
    val awayRedCards: Int,
    val homeSubstitutions: Int,
    val awaySubstitutions: Int,
    val totalEvents: Int
)

enum class MatchResult {
    WIN, DRAW, LOSS
}
