package com.femexfut.network

import com.femexfut.domain.entities.TeamStaff
import com.femexfut.domain.entities.TeamStaffRole
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class TeamStaffRemoteDto(
    val id: String,
    val ownerL1Id: String,
    val teamId: String,
    val name: String,
    val role: String,
    val photoUrl: String? = null,
    val isActive: Boolean = true,
    val syncVersion: Long = 1
)

@Serializable
data class TeamStaffRequestDto(
    val name: String,
    val role: String,
    val photoUrl: String? = null
)

class TeamStaffApi(private val client: ApiClient) {

    suspend fun list(teamId: String): NetworkResult<List<TeamStaff>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/teams/$teamId/staff")
        response.body<ApiResponse<List<TeamStaffRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    suspend fun create(teamId: String, request: TeamStaffRequestDto): NetworkResult<TeamStaff> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/teams/$teamId/staff") {
            setBody(request)
        }
        response.body<ApiResponse<TeamStaffRemoteDto>>().toNetworkResult { it.toDomain() }
    }

    suspend fun update(teamId: String, id: String, request: TeamStaffRequestDto): NetworkResult<TeamStaff> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/teams/$teamId/staff/$id") {
            setBody(request)
        }
        response.body<ApiResponse<TeamStaffRemoteDto>>().toNetworkResult { it.toDomain() }
    }

    suspend fun delete(teamId: String, id: String): NetworkResult<Unit> = safeCall {
        client.httpClient.delete("${client.getBaseUrl()}/teams/$teamId/staff/$id")
        NetworkResult.Success(Unit)
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun TeamStaffRemoteDto.toDomain(): TeamStaff = TeamStaff(
    id = id,
    ownerL1Id = ownerL1Id,
    teamId = teamId,
    name = name,
    role = try { TeamStaffRole.valueOf(role) } catch (_: Exception) { TeamStaffRole.AUXILIAR_TECNICO },
    photoUrl = photoUrl,
    isActive = isActive,
    syncVersion = syncVersion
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
