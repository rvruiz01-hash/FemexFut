package com.femexfut.data.repository

import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import kotlinx.coroutines.flow.Flow

interface PlayerRepository {
    fun getPlayersByTeam(teamId: String): Flow<List<Player>>
    fun getPlayersByTenant(tenantId: String): Flow<List<Player>>
    fun getPlayerById(id: String): Flow<Player?>

    /**
     * Creates a Player on the backend. The backend assigns the UUID and
     * returns the persisted record.
     */
    suspend fun createPlayer(
        teamId: String,
        name: String,
        position: PlayerPosition,
        jerseyNumber: Int? = null,
        birthDate: String? = null,
        photoUrl: String? = null,
        curp: String? = null
    ): Player

    /**
     * Persist an entire Player (used by SyncManager to apply server-pulled
     * changes). For UI-driven creation use [createPlayer].
     */
    suspend fun insertPlayer(player: Player)
    suspend fun updatePlayer(player: Player)
    suspend fun deletePlayer(id: String)
    suspend fun getPendingSyncPlayers(): List<Player>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
