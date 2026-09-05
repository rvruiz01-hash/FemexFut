package com.femexfut.data.repository

import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import kotlinx.coroutines.flow.Flow

interface PlayerRepository {
    fun getPlayersByTeam(teamId: String): Flow<List<Player>>
    fun getPlayersByOwnerL1(ownerL1Id: String): Flow<List<Player>>
    fun getPlayerById(id: String): Flow<Player?>

    suspend fun createPlayer(
        teamId: String,
        name: String,
        position: PlayerPosition,
        jerseyNumber: Int? = null,
        birthDate: String? = null,
        photoUrl: String? = null,
        curp: String? = null
    ): Player

    suspend fun insertPlayer(player: Player)
    suspend fun updatePlayer(player: Player)
    suspend fun deletePlayer(id: String)
    suspend fun getPendingSyncPlayers(): List<Player>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
