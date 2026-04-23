package com.femexfut.network

import com.femexfut.domain.entities.EventType
import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchEvent
import com.femexfut.domain.entities.MatchStatus
import com.femexfut.domain.entities.SyncStatus
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

/**
 * Wire DTOs for the /matches endpoints. Kept separate from the domain Match
 * so the wire format can evolve without touching domain logic.
 */
@Serializable
data class MatchRemoteDto(
    val id: String,
    val tenantId: String,
    val tournamentId: String,
    val homeTeamId: String,
    val awayTeamId: String,
    val refereeId: String? = null,
    val venueId: String? = null,
    val matchDate: String,
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val status: String = "SCHEDULED",
    val matchday: Int? = null,
    val notes: String? = null,
    val syncVersion: Long = 1,
    val homeTeamName: String? = null,
    val awayTeamName: String? = null
)

@Serializable
data class CreateMatchRequest(
    val tournamentId: String,
    val homeTeamId: String,
    val awayTeamId: String,
    val matchDate: String,
    val matchday: Int? = null,
    val refereeId: String? = null,
    val venueId: String? = null,
    val notes: String? = null
)

@Serializable
data class UpdateMatchRequest(
    val matchDate: String? = null,
    val matchday: Int? = null,
    val status: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null
)

/**
 * Remote data source for Match. Talks to the Ktor backend over HTTP.
 *
 * Notes:
 *  - Tenant scoping is done by the backend reading the JWT.
 *  - Backend generates the UUID on POST and returns the full record.
 *  - The response includes homeTeamName and awayTeamName resolved via JOIN
 *    on the backend, so the UI never needs to cross-reference the team list.
 */
class MatchApi(private val client: ApiClient) {

    suspend fun getMatches(tournamentId: String? = null): NetworkResult<List<Match>> = safeCall {
        val url = buildString {
            append("${client.getBaseUrl()}/matches")
            if (tournamentId != null) append("?tournamentId=$tournamentId")
        }
        val response = client.httpClient.get(url)
        response.body<ApiResponse<List<MatchRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    suspend fun createMatch(request: CreateMatchRequest): NetworkResult<Match> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/matches") {
            setBody(request)
        }
        response.body<ApiResponse<MatchRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun updateMatch(id: String, request: UpdateMatchRequest): NetworkResult<Match> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/matches/$id") {
            setBody(request)
        }
        response.body<ApiResponse<MatchRemoteDto>>()
            .toNetworkResult { it.toDomain() }
    }

    suspend fun deleteMatch(id: String): NetworkResult<Unit> = safeCall {
        val response = client.httpClient.delete("${client.getBaseUrl()}/matches/$id")
        response.body<ApiResponse<String>>()
            .toNetworkResult { }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun MatchRemoteDto.toDomain(): Match = Match(
    id = id,
    tenantId = tenantId,
    tournamentId = tournamentId,
    homeTeamId = homeTeamId,
    awayTeamId = awayTeamId,
    refereeId = refereeId,
    venueId = venueId,
    matchDate = matchDate,
    homeScore = homeScore,
    awayScore = awayScore,
    status = try { MatchStatus.valueOf(status) } catch (_: Exception) { MatchStatus.SCHEDULED },
    matchday = matchday,
    notes = notes,
    syncVersion = syncVersion,
    syncStatus = SyncStatus.SYNCED,
    isDeleted = false,
    // Nombres resueltos en el backend — se guardan en el domain como campos extra
    homeTeamName = homeTeamName,
    awayTeamName = awayTeamName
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
