package com.femexfut.data.repository

import com.femexfut.domain.entities.Team
import kotlinx.coroutines.flow.Flow

interface TeamRepository {
    fun getTeams(tenantId: String): Flow<List<Team>>
    fun getTeamById(id: String): Flow<Team?>
    suspend fun insertTeam(team: Team)
    suspend fun updateTeam(team: Team)
    suspend fun deleteTeam(id: String)
    suspend fun getPendingSyncTeams(): List<Team>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
