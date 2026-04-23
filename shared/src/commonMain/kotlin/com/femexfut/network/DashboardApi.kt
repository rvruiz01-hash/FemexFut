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

class DashboardApi(private val client: ApiClient) {

    suspend fun getStats(): NetworkResult<DashboardStatsDto> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/dashboard/stats")
        response.body<ApiResponse<DashboardStatsDto>>()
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
