package com.femexfut.network

import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import com.femexfut.domain.entities.TournamentStatus
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

/**
 * Wire DTOs for the /tournaments endpoints. Kept separate from the domain
 * Tournament so the wire format can evolve without touching domain logic.
 */
@Serializable
data class TournamentRemoteDto(
    val id: String,
    val tenantId: String,
    val name: String,
    val format: String,
    val status: String,
    val seasonId: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}",
    val syncVersion: Long = 1
)

@Serializable
data class CreateTournamentRequest(
    val name: String,
    val format: String = "LEAGUE",
    val seasonId: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}"
)

@Serializable
data class UpdateTournamentRequest(
    val name: String,
    val format: String,
    val status: String,
    val seasonId: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}"
)

/**
 * Remote data source for Tournament. Talks to the Ktor backend over HTTP.
 *
 * Notes:
 *  - Tenant scoping is done by the backend reading the JWT, so we do not pass
 *    tenantId on the URL — but we keep it implicit via auth token.
 *  - Backend generates the UUID on POST and returns the full record.
 *  - UPDATE endpoint is not yet exposed on the backend (TournamentRoutes only
 *    has GET/POST). [updateTournament] is wired for the day it lands.
 */
class TournamentApi(private val client: ApiClient) {

    suspend fun getTournaments(): NetworkResult<List<Tournament>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/tournaments")
        response.body<ApiResponse<List<TournamentRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    suspend fun createTournament(request: CreateTournamentRequest): NetworkResult<Tournament> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/tournaments") {
            setBody(request)
        }
        response.body<ApiResponse<TournamentRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun updateTournament(id: String, request: UpdateTournamentRequest): NetworkResult<Tournament> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/tournaments/$id") {
            setBody(request)
        }
        response.body<ApiResponse<TournamentRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun deleteTournament(id: String): NetworkResult<Unit> = safeCall {
        client.httpClient.delete("${client.getBaseUrl()}/tournaments/$id")
        NetworkResult.Success(Unit)
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun TournamentRemoteDto.toDomain(): Tournament = Tournament(
    id = id,
    tenantId = tenantId,
    seasonId = seasonId,
    name = name,
    format = try { TournamentFormat.valueOf(format) } catch (_: Exception) { TournamentFormat.LEAGUE },
    status = try { TournamentStatus.valueOf(status) } catch (_: Exception) { TournamentStatus.DRAFT },
    startDate = startDate,
    endDate = endDate,
    rules = rules,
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
