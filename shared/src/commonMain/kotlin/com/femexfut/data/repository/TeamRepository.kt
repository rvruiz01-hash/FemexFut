package com.femexfut.data.repository

import com.femexfut.domain.entities.Team
import kotlinx.coroutines.flow.Flow

interface TeamRepository {
    fun getTeams(ownerL1Id: String): Flow<List<Team>>
    fun getTeamById(id: String): Flow<Team?>

    /**
     * Crea un Team en el backend. tournamentId es OBLIGATORIO en el modelo nuevo.
     * dtUserId opcional. El backend asigna el UUID.
     */
    suspend fun createTeam(
        name: String,
        tournamentId: String,
        shortName: String? = null,
        colors: String = "{}",
        dtUserId: String? = null,
        logoUrl: String? = null
    ): Team

    suspend fun insertTeam(team: Team)
    suspend fun updateTeam(team: Team)
    suspend fun deleteTeam(id: String)

    /**
     * Replica el equipo (con DT y players) en otro torneo del mismo tenant.
     * Backend hace deep-copy: crea filas nuevas en `teams`, `dt_teams` y `players`.
     */
    suspend fun replicateTeam(id: String, targetTournamentId: String): Team

    suspend fun getPendingSyncTeams(): List<Team>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
