package com.femexfut.network

import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchStatus
import com.femexfut.domain.entities.SyncStatus
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class MatchRemoteDto(
    val id: String,
    val ownerL1Id: String,
    val tournamentId: String,
    val homeTeamId: String,
    val awayTeamId: String,
    val venueId: String? = null,
    val matchDate: String,
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val status: String = "SCHEDULED",
    val matchday: Int? = null,
    val notes: String? = null,
    val syncVersion: Long = 1,
    val homeTeamName: String? = null,
    val awayTeamName: String? = null,
    val refereeUserIds: List<String> = emptyList(),
    val startersPerTeam: Int? = null,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

@Serializable
data class CreateMatchRequest(
    val tournamentId: String,
    val homeTeamId: String,
    val awayTeamId: String,
    val matchDate: String,
    val matchday: Int,                            // V3: jornada requerida
    val venueId: String? = null,
    val notes: String? = null,
    val startersPerTeam: Int? = null,             // null → backend hereda del torneo
    val substitutions: String? = null,
    val periodMinutes: Int? = null,
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean? = null,
    val minStaffCount: Int? = null
)

@Serializable
data class UpdateMatchRequest(
    val matchDate: String? = null,
    val matchday: Int? = null,
    val status: String? = null,
    val homeScore: Int? = null,
    val awayScore: Int? = null,
    val startersPerTeam: Int? = null,
    val substitutions: String? = null,
    val periodMinutes: Int? = null,
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean? = null,
    val minStaffCount: Int? = null
)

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

    suspend fun getMatchById(id: String): NetworkResult<Match> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/matches/$id")
        response.body<ApiResponse<MatchRemoteDto>>()
            .toNetworkResult { it.toDomain() }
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
    ownerL1Id = ownerL1Id,
    tournamentId = tournamentId,
    homeTeamId = homeTeamId,
    awayTeamId = awayTeamId,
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
    homeTeamName = homeTeamName,
    awayTeamName = awayTeamName,
    refereeUserIds = refereeUserIds,
    startersPerTeam = startersPerTeam,
    substitutions = substitutions,
    periodMinutes = periodMinutes,
    substitutesCount = substitutesCount,
    requiresBackupGoalkeeper = requiresBackupGoalkeeper,
    minStaffCount = minStaffCount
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
