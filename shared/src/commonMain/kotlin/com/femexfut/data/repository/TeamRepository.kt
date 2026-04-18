package com.femexfut.data.repository

import com.femexfut.domain.entities.Team
import kotlinx.coroutines.flow.Flow

interface TeamRepository {
    fun getTeams(tenantId: String): Flow<List<Team>>
    fun getTeamById(id: String): Flow<Team?>

    /**
     * Creates a Team on the backend. The backend assigns the UUID and
     * returns the persisted record.
     */
    suspend fun createTeam(
        name: String,
        shortName: String? = null,
        colors: String = "{}",
        delegateId: String? = null,
        logoUrl: String? = null
    ): Team

    /**
     * Persist an entire Team (used by SyncManager to apply server-pulled
     * changes). For UI-driven creation use [createTeam] instead so the
     * backend assigns the id.
     */
    suspend fun insertTeam(team: Team)
    suspend fun updateTeam(team: Team)
    suspend fun deleteTeam(id: String)
    suspend fun getPendingSyncTeams(): List<Team>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
