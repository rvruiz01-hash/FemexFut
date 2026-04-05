package com.femexfut.services

import kotlinx.serialization.Serializable

@Serializable
data class DashboardStats(
    val teams: Long,
    val players: Long,
    val tournaments: Long,
    val matches: Long
)

class DashboardService(
    private val teamService: TeamService,
    private val playerService: PlayerService,
    private val tournamentService: TournamentService,
    private val matchService: MatchService
) {
    fun getStats(tenantId: String): DashboardStats {
        return DashboardStats(
            teams = teamService.getTeamCount(tenantId),
            players = playerService.getPlayerCount(tenantId),
            tournaments = tournamentService.getTournamentCount(tenantId),
            matches = matchService.getMatchCount(tenantId)
        )
    }
}
