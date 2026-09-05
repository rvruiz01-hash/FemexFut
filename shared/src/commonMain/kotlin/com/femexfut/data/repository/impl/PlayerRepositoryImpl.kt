package com.femexfut.data.repository.impl

import com.femexfut.data.repository.PlayerRepository
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.network.CreatePlayerRequest
import com.femexfut.network.NetworkResult
import com.femexfut.network.PlayerApi
import com.femexfut.network.UpdatePlayerRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Phase 1 implementation: HTTP-only, no local cache.
 *
 * The backend's GET /players already filters by tenantId (read from JWT)
 * so [getPlayersByTenant] simply requests the full list. Per-team filtering
 * uses the same endpoint with a `teamId` query param.
 *
 * Reactive UX is achieved via [refreshTrigger]: any successful write fires
 * the trigger and active flows re-fetch. Phase 2 will replace this with a
 * SQLDelight-backed observable cache plus background sync.
 */
class PlayerRepositoryImpl(
    private val playerApi: PlayerApi
) : PlayerRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun getPlayersByOwnerL1(ownerL1Id: String): Flow<List<Player>> {
        return refreshTrigger
            .onStart { emit(Unit) }
            .map {
                when (val result = playerApi.getPlayers(teamId = null)) {
                    is NetworkResult.Success -> result.data
                    is NetworkResult.Error -> throw RuntimeException(result.message)
                    is NetworkResult.Loading -> emptyList()
                }
            }
    }

    override fun getPlayersByTeam(teamId: String): Flow<List<Player>> {
        return refreshTrigger
            .onStart { emit(Unit) }
            .map {
                when (val result = playerApi.getPlayers(teamId = teamId)) {
                    is NetworkResult.Success -> result.data
                    is NetworkResult.Error -> throw RuntimeException(result.message)
                    is NetworkResult.Loading -> emptyList()
                }
            }
    }

    override fun getPlayerById(id: String): Flow<Player?> {
        // Backend has no GET /players/{id} endpoint exposed yet. Wire it
        // when a detail screen needs it.
        return flowOf(null)
    }

    override suspend fun createPlayer(
        teamId: String,
        name: String,
        position: PlayerPosition,
        jerseyNumber: Int?,
        birthDate: String?,
        photoUrl: String?,
        curp: String?
    ): Player {
        val request = CreatePlayerRequest(
            teamId = teamId,
            name = name,
            position = position.name,
            jerseyNumber = jerseyNumber,
            birthDate = birthDate,
            photoUrl = photoUrl,
            curp = curp
        )
        return when (val result = playerApi.createPlayer(request)) {
            is NetworkResult.Success -> {
                refreshTrigger.tryEmit(Unit)
                result.data
            }
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from createPlayer")
        }
    }

    override suspend fun insertPlayer(player: Player) {
        // Used by SyncManager. Forwards to createPlayer in Phase 1
        // (backend will mint a fresh UUID; SyncManager is not active yet).
        // Phase 2 will route this to PlayerLocalDataSource.upsert.
        createPlayer(
            teamId = player.teamId,
            name = player.name,
            position = player.position,
            jerseyNumber = player.jerseyNumber,
            birthDate = player.birthDate,
            photoUrl = player.photoUrl,
            curp = player.curp
        )
    }

    override suspend fun updatePlayer(player: Player) {
        val request = UpdatePlayerRequest(
            teamId = player.teamId,
            name = player.name,
            position = player.position.name,
            jerseyNumber = player.jerseyNumber,
            birthDate = player.birthDate,
            photoUrl = player.photoUrl,
            curp = player.curp
        )
        when (val result = playerApi.updatePlayer(player.id, request)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    override suspend fun deletePlayer(id: String) {
        when (val result = playerApi.deletePlayer(id)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    override suspend fun getPendingSyncPlayers(): List<Player> = emptyList()

    override suspend fun markAsSynced(id: String, newVersion: Long) {
        // No-op in Phase 1 (no local cache to mark).
    }
}
