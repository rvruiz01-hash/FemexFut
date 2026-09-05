package com.femexfut.network

import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import com.femexfut.domain.entities.TournamentStatus
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class TournamentRemoteDto(
    val id: String,
    val ownerL1Id: String,
    val name: String,
    val format: String,
    val status: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}",
    val syncVersion: Long = 1,
    val matchCount: Int = 0,
    val startersPerTeam: Int? = null,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

@Serializable
data class CreateTournamentRequest(
    val name: String,
    val format: String = "LEAGUE",
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}",
    val startersPerTeam: Int? = 11,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    val substitutesCount: Int? = 7,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

@Serializable
data class StandingRow(
    val teamId: String,
    val teamName: String,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val goalDifference: Int,
    val points: Int,
    val position: Int
)

@Serializable
data class UpdateTournamentRequest(
    val name: String,
    val format: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}",
    val startersPerTeam: Int? = 11,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    val substitutesCount: Int? = 7,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

@Serializable
data class GenerateFixturesRequestDto(
    val tournamentId: String,
    val doubleRound: Boolean = true,
    // V3: overrides explícitos para todos los partidos generados.
    // Si null, el backend usa los defaults del torneo.
    val startersPerTeam: Int? = null,
    val substitutions: String? = null,
    val periodMinutes: Int? = null,
    // V4: lineup format overrides para todos los partidos generados.
    val substitutesCount: Int? = null,
    val requiresBackupGoalkeeper: Boolean? = null,
    val minStaffCount: Int? = null
)

@Serializable
data class GenerateFixturesResponseDto(
    val matchesCreated: Int,
    // No deserializamos cada match acá — el flow es: refrescar lista de partidos
    // después del generate. Sólo necesitamos el conteo para mostrar feedback.
    // Por eso `matches` no se incluye en este DTO.
)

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

    suspend fun getStandings(tournamentId: String): NetworkResult<List<StandingRow>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/tournaments/$tournamentId/standings")
        response.body<ApiResponse<List<StandingRow>>>()
            .toNetworkResult { it }
    }

    /**
     * Genera las jornadas (fixtures) round-robin del torneo. El backend crea
     * todos los partidos en estado SCHEDULED y deja el torneo en ACTIVE.
     * Devolvemos sólo la cantidad de partidos creados — el detalle viene
     * después de un getMatches() refresh.
     */
    suspend fun generateFixtures(
        tournamentId: String,
        doubleRound: Boolean = true,
        startersPerTeam: Int? = null,
        substitutions: String? = null,
        periodMinutes: Int? = null,
        substitutesCount: Int? = null,
        requiresBackupGoalkeeper: Boolean? = null,
        minStaffCount: Int? = null
    ): NetworkResult<Int> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/tournaments/$tournamentId/generate-fixtures") {
            setBody(GenerateFixturesRequestDto(
                tournamentId = tournamentId,
                doubleRound = doubleRound,
                startersPerTeam = startersPerTeam,
                substitutions = substitutions,
                periodMinutes = periodMinutes,
                substitutesCount = substitutesCount,
                requiresBackupGoalkeeper = requiresBackupGoalkeeper,
                minStaffCount = minStaffCount
            ))
        }
        // El backend responde con `{ matchesCreated: Int, matches: [...] }` envuelto
        // en ApiResponse. Acá sólo nos interesa el conteo para mostrar feedback.
        response.body<ApiResponse<GenerateFixturesResponseDto>>()
            .toNetworkResult { it.matchesCreated }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun TournamentRemoteDto.toDomain(): Tournament = Tournament(
    id = id,
    ownerL1Id = ownerL1Id,
    name = name,
    format = try { TournamentFormat.valueOf(format) } catch (_: Exception) { TournamentFormat.LEAGUE },
    status = try { TournamentStatus.valueOf(status) } catch (_: Exception) { TournamentStatus.DRAFT },
    startDate = startDate,
    endDate = endDate,
    rules = rules,
    syncVersion = syncVersion,
    syncStatus = SyncStatus.SYNCED,
    isDeleted = false,
    matchCount = matchCount,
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
