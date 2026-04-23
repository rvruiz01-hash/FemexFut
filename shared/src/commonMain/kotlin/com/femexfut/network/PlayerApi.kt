package com.femexfut.network

import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.SyncStatus
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

/** Wire DTO matching backend PlayerResponse. */
@Serializable
data class PlayerRemoteDto(
    val id: String,
    val tenantId: String,
    val teamId: String,
    val name: String,
    val jerseyNumber: Int? = null,
    val position: String,
    val birthDate: String? = null,
    val photoUrl: String? = null,
    val curp: String? = null,
    val isActive: Boolean = true,
    val syncVersion: Long = 1
)

@Serializable
data class CreatePlayerRequest(
    val teamId: String,
    val name: String,
    val position: String,
    val jerseyNumber: Int? = null,
    val birthDate: String? = null,
    val photoUrl: String? = null,
    val curp: String? = null
)

@Serializable
data class UpdatePlayerRequest(
    val teamId: String,
    val name: String,
    val position: String,
    val jerseyNumber: Int? = null,
    val birthDate: String? = null,
    val photoUrl: String? = null,
    val curp: String? = null
)

/**
 * Remote data source for Player. Talks to /api/v1/players on the backend.
 * Tenant scoping is done server-side via JWT.
 */
class PlayerApi(private val client: ApiClient) {

    /** Fetches all players for the tenant, optionally filtered by teamId. */
    suspend fun getPlayers(teamId: String? = null): NetworkResult<List<Player>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/players") {
            if (teamId != null) parameter("teamId", teamId)
        }
        response.body<ApiResponse<List<PlayerRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    suspend fun createPlayer(request: CreatePlayerRequest): NetworkResult<Player> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/players") {
            setBody(request)
        }
        response.body<ApiResponse<PlayerRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun updatePlayer(id: String, request: UpdatePlayerRequest): NetworkResult<Player> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/players/$id") {
            setBody(request)
        }
        response.body<ApiResponse<PlayerRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun deletePlayer(id: String): NetworkResult<Unit> = safeCall {
        client.httpClient.delete("${client.getBaseUrl()}/players/$id")
        NetworkResult.Success(Unit)
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun PlayerRemoteDto.toDomain(): Player = Player(
    id = id,
    tenantId = tenantId,
    teamId = teamId,
    name = name,
    jerseyNumber = jerseyNumber,
    position = try { PlayerPosition.valueOf(position) } catch (_: Exception) { PlayerPosition.MID },
    birthDate = birthDate,
    photoUrl = photoUrl,
    curp = curp,
    isActive = isActive,
    syncVersion = syncVersion,
    syncStatus = SyncStatus.SYNCED,
    isDeleted = false
)

private inline fun <DTO, T> ApiResponse<DTO>.toNetworkResult(
    transform: (DTO) -> T
): NetworkResult<T> {
    return if (success && data != null) {
        NetworkResult.Success(transform(data))
    } else {
        NetworkResult.Error(error ?: "Request failed")
    }
}
