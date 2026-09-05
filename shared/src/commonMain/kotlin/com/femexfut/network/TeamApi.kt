package com.femexfut.network

import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Team
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

/**
 * Wire DTOs para /teams. tournamentId es OBLIGATORIO en el modelo nuevo
 * (un equipo pertenece a un único torneo). dtUserId opcional asigna un DT
 * y dtName viene del JOIN del backend (sólo lectura).
 */
@Serializable
data class TeamRemoteDto(
    val id: String,
    val ownerL1Id: String,
    val tournamentId: String,
    val name: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val dtUserId: String? = null,
    val dtName: String? = null,
    val syncVersion: Long = 1
)

@Serializable
data class CreateTeamRequest(
    val name: String,
    val tournamentId: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val dtUserId: String? = null
)

@Serializable
data class UpdateTeamRequest(
    val name: String,
    val tournamentId: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val dtUserId: String? = null
)

@Serializable
data class ReplicateTeamRequest(val targetTournamentId: String)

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

    /**
     * Replica el equipo (con DT y players) en otro torneo del mismo tenant.
     * El backend hace deep-copy: crea nuevas filas en `teams`, `dt_teams` y `players`.
     */
    suspend fun replicateTeam(id: String, targetTournamentId: String): NetworkResult<Team> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/teams/$id/replicate") {
            setBody(ReplicateTeamRequest(targetTournamentId))
        }
        response.body<ApiResponse<TeamRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun TeamRemoteDto.toDomain(): Team = Team(
    id = id,
    ownerL1Id = ownerL1Id,
    tournamentId = tournamentId,
    name = name,
    shortName = shortName,
    logoUrl = logoUrl,
    colors = colors,
    dtUserId = dtUserId,
    dtName = dtName,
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
