package com.femexfut.network

import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class DashboardStatsDto(
    val teams: Long,
    val players: Long,
    val tournaments: Long,
    val matches: Long
)

@Serializable
data class DashboardMatchSummaryDto(
    val id: String,
    val matchDate: String,
    val matchday: Int? = null,
    val tournamentName: String,
    val homeTeamName: String,
    val awayTeamName: String,
    val homeScore: Int,
    val awayScore: Int,
    val status: String
)

@Serializable
data class TopScorerDto(
    val playerId: String,
    val playerName: String,
    val teamName: String,
    val goals: Int
)

@Serializable
data class DashboardAlertDto(
    val type: String,
    val message: String,
    val count: Int
)

@Serializable
data class DashboardOverviewDto(
    val stats: DashboardStatsDto,
    val upcomingMatches: List<DashboardMatchSummaryDto> = emptyList(),
    val recentResults: List<DashboardMatchSummaryDto> = emptyList(),
    val topScorers: List<TopScorerDto> = emptyList(),
    val alerts: List<DashboardAlertDto> = emptyList()
)

class DashboardApi(private val client: ApiClient) {

    suspend fun getStats(): NetworkResult<DashboardStatsDto> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/dashboard/stats")
        response.body<ApiResponse<DashboardStatsDto>>()
            .toNetworkResult { it }
    }

    suspend fun getOverview(): NetworkResult<DashboardOverviewDto> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/dashboard/overview")
        response.body<ApiResponse<DashboardOverviewDto>>()
            .toNetworkResult { it }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private inline fun <DTO, T> ApiResponse<DTO>.toNetworkResult(
    transform: (DTO) -> T
): NetworkResult<T> {
    return if (success && data != null) {
        NetworkResult.Success(transform(data))
    } else {
        NetworkResult.Error(error ?: "Request failed")
    }
}
