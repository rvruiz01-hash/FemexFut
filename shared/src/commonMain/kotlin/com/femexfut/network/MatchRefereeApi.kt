package com.femexfut.network

import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class MatchRefereeRequestDto(
    val role: String, // CENTRAL | ASSISTANT_1 | ASSISTANT_2
    val userId: String? = null,
    val name: String? = null,
    val licenseNumber: String? = null
)

@Serializable
data class MatchRefereeResponseDto(
    val id: String,
    val matchId: String,
    val role: String,
    val userId: String? = null,
    val name: String,
    val licenseNumber: String? = null,
    val assignedAt: String,
    val assignedBy: String? = null
)

@Serializable
data class SetMatchRefereesRequestDto(val referees: List<MatchRefereeRequestDto>)

class MatchRefereeApi(private val client: ApiClient) {

    suspend fun list(matchId: String): NetworkResult<List<MatchRefereeResponseDto>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/matches/$matchId/referees")
        response.body<ApiResponse<List<MatchRefereeResponseDto>>>().toNetworkResult { it }
    }

    suspend fun setAll(
        matchId: String,
        referees: List<MatchRefereeRequestDto>
    ): NetworkResult<List<MatchRefereeResponseDto>> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/matches/$matchId/referees") {
            setBody(SetMatchRefereesRequestDto(referees))
        }
        response.body<ApiResponse<List<MatchRefereeResponseDto>>>().toNetworkResult { it }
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
