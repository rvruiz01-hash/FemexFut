package com.femexfut.data.repository.impl

import com.femexfut.data.repository.TeamRepository
import com.femexfut.domain.entities.Team
import com.femexfut.network.CreateTeamRequest
import com.femexfut.network.NetworkResult
import com.femexfut.network.TeamApi
import com.femexfut.network.UpdateTeamRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Implementación HTTP-only (sin cache local activo). El backend ya filtra los
 * equipos por rol del JWT, así que el ownerL1Id que recibe el flow se usa
 * sólo a nivel semántico (no se manda en URL).
 */
class TeamRepositoryImpl(
    private val teamApi: TeamApi
) : TeamRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun getTeams(ownerL1Id: String): Flow<List<Team>> {
        return refreshTrigger
            .onStart { emit(Unit) }
            .map {
                when (val result = teamApi.getTeams()) {
                    is NetworkResult.Success -> result.data
                    is NetworkResult.Error -> throw RuntimeException(result.message)
                    is NetworkResult.Loading -> emptyList()
                }
            }
    }

    override fun getTeamById(id: String): Flow<Team?> = flowOf(null)

    override suspend fun createTeam(
        name: String,
        tournamentId: String,
        shortName: String?,
        colors: String,
        dtUserId: String?,
        logoUrl: String?
    ): Team {
        val request = CreateTeamRequest(
            name = name,
            tournamentId = tournamentId,
            shortName = shortName,
            logoUrl = logoUrl,
            colors = colors,
            dtUserId = dtUserId
        )
        return when (val result = teamApi.createTeam(request)) {
            is NetworkResult.Success -> {
                refreshTrigger.tryEmit(Unit)
                result.data
            }
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from createTeam")
        }
    }

    override suspend fun insertTeam(team: Team) {
        createTeam(
            name = team.name,
            tournamentId = team.tournamentId,
            shortName = team.shortName,
            colors = team.colors,
            dtUserId = team.dtUserId,
            logoUrl = team.logoUrl
        )
    }

    override suspend fun updateTeam(team: Team) {
        val request = UpdateTeamRequest(
            name = team.name,
            tournamentId = team.tournamentId,
            shortName = team.shortName,
            logoUrl = team.logoUrl,
            colors = team.colors,
            dtUserId = team.dtUserId
        )
        when (val result = teamApi.updateTeam(team.id, request)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    override suspend fun deleteTeam(id: String) {
        when (val result = teamApi.deleteTeam(id)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    override suspend fun replicateTeam(id: String, targetTournamentId: String): Team {
        return when (val result = teamApi.replicateTeam(id, targetTournamentId)) {
            is NetworkResult.Success -> {
                refreshTrigger.tryEmit(Unit)
                result.data
            }
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from replicateTeam")
        }
    }

    override suspend fun getPendingSyncTeams(): List<Team> = emptyList()

    override suspend fun markAsSynced(id: String, newVersion: Long) { /* no-op */ }
}
