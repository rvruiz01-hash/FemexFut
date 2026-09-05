package com.femexfut.network

import com.femexfut.domain.entities.DeactivationReason
import com.femexfut.domain.entities.PlayerSuspension
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class PlayerSuspensionRemoteDto(
    val id: String,
    val playerId: String,
    val playerName: String,
    val teamId: String,
    val teamName: String,
    val reason: String,
    val startsAt: String,
    val endsAt: String? = null,
    val matchesCount: Int? = null,
    val matchesRemaining: Int? = null,
    val isActive: Boolean,
    val deactivatedAt: String? = null,
    val deactivationReason: String? = null,
    val createdAt: String,
    val createdBy: String? = null,
    val syncVersion: Long = 1
)

@Serializable
data class PlayerSuspensionCreateDto(
    val playerId: String,
    val reason: String,
    val startsAt: String,
    val endsAt: String? = null,
    val matchesCount: Int? = null
)

@Serializable
data class PlayerSuspensionUpdateDto(
    val reason: String,
    val startsAt: String,
    val endsAt: String? = null,
    val matchesCount: Int? = null,
    val matchesRemaining: Int? = null
)

class PlayerSuspensionApi(private val client: ApiClient) {

    suspend fun list(
        activeOnly: Boolean? = null,
        playerId: String? = null,
        teamId: String? = null
    ): NetworkResult<List<PlayerSuspension>> = safeCall {
        val url = buildString {
            append(client.getBaseUrl()).append("/admin/suspensions")
            val params = mutableListOf<String>()
            activeOnly?.let { params.add("activeOnly=$it") }
            playerId?.let { params.add("playerId=$it") }
            teamId?.let { params.add("teamId=$it") }
            if (params.isNotEmpty()) append("?").append(params.joinToString("&"))
        }
        val response = client.httpClient.get(url)
        response.body<ApiResponse<List<PlayerSuspensionRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    suspend fun create(dto: PlayerSuspensionCreateDto): NetworkResult<PlayerSuspension> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/admin/suspensions") { setBody(dto) }
        response.body<ApiResponse<PlayerSuspensionRemoteDto>>().toNetworkResult { it.toDomain() }
    }

    suspend fun update(id: String, dto: PlayerSuspensionUpdateDto): NetworkResult<PlayerSuspension> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/admin/suspensions/$id") { setBody(dto) }
        response.body<ApiResponse<PlayerSuspensionRemoteDto>>().toNetworkResult { it.toDomain() }
    }

    suspend fun cancel(id: String): NetworkResult<Unit> = safeCall {
        client.httpClient.delete("${client.getBaseUrl()}/admin/suspensions/$id")
        NetworkResult.Success(Unit)
    }

    suspend fun getForPlayer(playerId: String): NetworkResult<List<PlayerSuspension>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/players/$playerId/suspensions")
        response.body<ApiResponse<List<PlayerSuspensionRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun PlayerSuspensionRemoteDto.toDomain(): PlayerSuspension = PlayerSuspension(
    id = id,
    playerId = playerId,
    playerName = playerName,
    teamId = teamId,
    teamName = teamName,
    reason = reason,
    startsAt = startsAt,
    endsAt = endsAt,
    matchesCount = matchesCount,
    matchesRemaining = matchesRemaining,
    isActive = isActive,
    deactivatedAt = deactivatedAt,
    deactivationReason = deactivationReason?.let {
        try { DeactivationReason.valueOf(it) } catch (_: Exception) { null }
    },
    createdAt = createdAt,
    createdBy = createdBy,
    syncVersion = syncVersion
)

private inline fun <DTO, T> ApiResponse<DTO>.toNetworkResult(
    transform: (DTO) -> T
): NetworkResult<T> {
    return if (success && data != null) NetworkResult.Success(transform(data))
    else NetworkResult.Error(error ?: "Request failed")
}
