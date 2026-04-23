package com.femexfut.network

import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Team
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

/**
 * Wire DTOs for the /teams endpoints. Kept separate from the domain Team
 * so the wire format can evolve without touching domain logic.
 */
@Serializable
data class TeamRemoteDto(
    val id: String,
    val tenantId: String,
    val name: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val delegateId: String? = null,
    val isActive: Boolean = true,
    val syncVersion: Long = 1
)

@Serializable
data class CreateTeamRequest(
    val name: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val delegateId: String? = null
)

@Serializable
data class UpdateTeamRequest(
    val name: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val delegateId: String? = null
)

/**
 * Remote data source for Team. Talks to the Ktor backend over HTTP.
 *
 * Notes:
 *  - Tenant scoping is done by the backend reading the JWT, so we do not pass
 *    tenantId on the URL — but we still accept it as a parameter for symmetry
 *    and so the local data source (Phase 2) can use it for cache filtering.
 *  - Backend generates the UUID on POST and returns the full record.
 */
class TeamApi(private val client: ApiClient) {

    suspend fun getTeams(): NetworkResult<List<Team>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/teams")
        response.body<ApiResponse<List<TeamRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    suspend fun createTeam(request: CreateTeamRequest): NetworkResult<Team> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/teams") {
            setBody(request)
        }
        response.body<ApiResponse<TeamRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun updateTeam(id: String, request: UpdateTeamRequest): NetworkResult<Team> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/teams/$id") {
            setBody(request)
        }
        response.body<ApiResponse<TeamRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun deleteTeam(id: String): NetworkResult<Unit> = safeCall {
        client.httpClient.delete("${client.getBaseUrl()}/teams/$id")
        NetworkResult.Success(Unit)
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun TeamRemoteDto.toDomain(): Team = Team(
    id = id,
    tenantId = tenantId,
    name = name,
    shortName = shortName,
    logoUrl = logoUrl,
    colors = colors,
    delegateId = delegateId,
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
