package com.femexfut.data.repository

import com.femexfut.domain.entities.Player
import kotlinx.coroutines.flow.Flow

interface PlayerRepository {
    fun getPlayersByTeam(teamId: String): Flow<List<Player>>
    fun getPlayersByTenant(tenantId: String): Flow<List<Player>>
    fun getPlayerById(id: String): Flow<Player?>
    suspend fun insertPlayer(player: Player)
    suspend fun updatePlayer(player: Player)
    suspend fun deletePlayer(id: String)
    suspend fun getPendingSyncPlayers(): List<Player>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
