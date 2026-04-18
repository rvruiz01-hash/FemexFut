package com.femexfut.data.local

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.femexfut.db.FemexFutDatabase
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock

/**
 * Local cache for Player backed by SQLDelight.
 *
 * Phase 1 (current): NOT wired into the active PlayerRepository. Kept for
 * reference and to preserve the offline-first infrastructure for Phase 2.
 *
 * Phase 2 (planned): PlayerRepositoryImpl will combine this with PlayerApi
 * for offline-first reads / queued writes / SyncManager-driven updates.
 */
class PlayerLocalDataSource(
    private val database: FemexFutDatabase
) {
    private val queries get() = database.playerQueries

    fun observeByTeam(teamId: String): Flow<List<Player>> {
        return queries.getPlayersByTeam(teamId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }
    }

    fun observeByTenant(tenantId: String): Flow<List<Player>> {
        return queries.getPlayersByTenant(tenantId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }
    }

    fun observeById(id: String): Flow<Player?> {
        return queries.getPlayerById(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it?.toDomain() }
    }

    suspend fun upsert(player: Player) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.insertPlayer(
            id = player.id,
            tenant_id = player.tenantId,
            team_id = player.teamId,
            name = player.name,
            jersey_number = player.jerseyNumber?.toLong(),
            position = player.position.name,
            birth_date = player.birthDate,
            photo_url = player.photoUrl,
            curp = player.curp,
            is_active = if (player.isActive) 1L else 0L,
            created_at = now,
            updated_at = now,
            sync_version = player.syncVersion,
            sync_status = player.syncStatus.name,
            last_modified_at = now,
            last_modified_by = null,
            is_deleted = if (player.isDeleted) 1L else 0L
        )
    }

    suspend fun update(player: Player) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.updatePlayer(
            team_id = player.teamId,
            name = player.name,
            jersey_number = player.jerseyNumber?.toLong(),
            position = player.position.name,
            birth_date = player.birthDate,
            photo_url = player.photoUrl,
            curp = player.curp,
            is_active = if (player.isActive) 1L else 0L,
            updated_at = now,
            sync_version = player.syncVersion + 1,
            last_modified_at = now,
            last_modified_by = null,
            id = player.id
        )
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.deletePlayer(updated_at = now, last_modified_at = now, id = id)
    }

    suspend fun getPendingSync(): List<Player> = withContext(Dispatchers.IO) {
        queries.getPendingSync().executeAsList().map { it.toDomain() }
    }

    suspend fun markAsSynced(id: String, newVersion: Long) = withContext(Dispatchers.IO) {
        queries.markAsSynced(sync_version = newVersion, id = id)
    }
}

private fun com.femexfut.db.PlayerEntity.toDomain(): Player {
    return Player(
        id = id,
        tenantId = tenant_id,
        teamId = team_id,
        name = name,
        jerseyNumber = jersey_number?.toInt(),
        position = try { PlayerPosition.valueOf(position) } catch (_: Exception) { PlayerPosition.MID },
        birthDate = birth_date,
        photoUrl = photo_url,
        curp = curp,
        isActive = is_active == 1L,
        syncVersion = sync_version,
        syncStatus = try { SyncStatus.valueOf(sync_status) } catch (_: Exception) { SyncStatus.SYNCED },
        isDeleted = is_deleted == 1L
    )
}
