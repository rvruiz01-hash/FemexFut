package com.femexfut.network

import com.femexfut.domain.entities.LineupPlayerEntry
import com.femexfut.domain.entities.LineupPlayerRole
import com.femexfut.domain.entities.LineupStaffEntry
import com.femexfut.domain.entities.MatchLineup
import com.femexfut.domain.entities.MatchLineupStatus
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class LineupPlayerEntryDto(
    val playerId: String,
    val role: String,
    val isBackupGoalkeeper: Boolean = false
)

@Serializable
data class LineupStaffEntryDto(
    val teamStaffId: String
)

@Serializable
data class MatchLineupRemoteDto(
    val id: String,
    val matchId: String,
    val teamId: String,
    val status: String,
    val captainPlayerId: String? = null,
    val goalkeeperPlayerId: String? = null,
    val players: List<LineupPlayerEntryDto> = emptyList(),
    val staff: List<LineupStaffEntryDto> = emptyList(),
    val submittedBy: String? = null,
    val submittedAt: String? = null,
    val lastModifiedBy: String? = null,
    val lastModifiedAt: String? = null,
    val syncVersion: Long = 1
)

@Serializable
data class MatchLineupRequestDto(
    val status: String,
    val captainPlayerId: String? = null,
    val goalkeeperPlayerId: String? = null,
    val players: List<LineupPlayerEntryDto>,
    val staff: List<LineupStaffEntryDto>
)

class MatchLineupApi(private val client: ApiClient) {

    suspend fun list(matchId: String): NetworkResult<List<MatchLineup>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/matches/$matchId/lineups")
        response.body<ApiResponse<List<MatchLineupRemoteDto>>>()
            .toNetworkResult { list -> list.map { it.toDomain() } }
    }

    suspend fun getForTeam(matchId: String, teamId: String): NetworkResult<MatchLineup> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/matches/$matchId/lineups/$teamId")
        response.body<ApiResponse<MatchLineupRemoteDto>>().toNetworkResult { it.toDomain() }
    }

    suspend fun save(
        matchId: String,
        teamId: String,
        request: MatchLineupRequestDto
    ): NetworkResult<MatchLineup> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/matches/$matchId/lineups/$teamId") {
            setBody(request)
        }
        response.body<ApiResponse<MatchLineupRemoteDto>>().toNetworkResult { it.toDomain() }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun MatchLineupRemoteDto.toDomain(): MatchLineup = MatchLineup(
    id = id,
    matchId = matchId,
    teamId = teamId,
    status = try { MatchLineupStatus.valueOf(status) } catch (_: Exception) { MatchLineupStatus.DRAFT },
    captainPlayerId = captainPlayerId,
    goalkeeperPlayerId = goalkeeperPlayerId,
    players = players.map {
        LineupPlayerEntry(
            playerId = it.playerId,
            role = try { LineupPlayerRole.valueOf(it.role) } catch (_: Exception) { LineupPlayerRole.STARTER },
            isBackupGoalkeeper = it.isBackupGoalkeeper
        )
    },
    staff = staff.map { LineupStaffEntry(teamStaffId = it.teamStaffId) },
    submittedBy = submittedBy,
    submittedAt = submittedAt,
    lastModifiedBy = lastModifiedBy,
    lastModifiedAt = lastModifiedAt,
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
