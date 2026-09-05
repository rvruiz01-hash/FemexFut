package com.femexfut.data.local

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.femexfut.db.FemexFutDatabase
import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Team
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock

/**
 * Cache local de Team (SQLDelight). Adaptado al schema nuevo:
 * owner_l1_id (renombrado de tenant_id), tournament_id NOT NULL, dt_user_id/dt_name.
 */
class TeamLocalDataSource(
    private val database: FemexFutDatabase
) {
    private val queries get() = database.teamQueries

    fun observeTeams(ownerL1Id: String): Flow<List<Team>> {
        return queries.getTeamsByOwnerL1(ownerL1Id)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }
    }

    fun observeTeamById(id: String): Flow<Team?> {
        return queries.getTeamById(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it?.toDomain() }
    }

    suspend fun upsert(team: Team) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.insertTeam(
            id = team.id,
            owner_l1_id = team.ownerL1Id,
            tournament_id = team.tournamentId,
            name = team.name,
            short_name = team.shortName,
            logo_url = team.logoUrl,
            colors = team.colors,
            dt_user_id = team.dtUserId,
            dt_name = team.dtName,
            created_at = now,
            updated_at = now,
            sync_version = team.syncVersion,
            sync_status = team.syncStatus.name,
            last_modified_at = now,
            last_modified_by = team.dtUserId,
            is_deleted = if (team.isDeleted) 1L else 0L
        )
    }

    suspend fun update(team: Team) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.updateTeam(
            tournament_id = team.tournamentId,
            name = team.name,
            short_name = team.shortName,
            logo_url = team.logoUrl,
            colors = team.colors,
            dt_user_id = team.dtUserId,
            dt_name = team.dtName,
            updated_at = now,
            sync_version = team.syncVersion + 1,
            last_modified_at = now,
            last_modified_by = team.dtUserId,
            id = team.id
        )
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.deleteTeam(updated_at = now, last_modified_at = now, id = id)
    }

    suspend fun getPendingSync(): List<Team> = withContext(Dispatchers.IO) {
        queries.getPendingSync().executeAsList().map { it.toDomain() }
    }

    suspend fun markAsSynced(id: String, newVersion: Long) = withContext(Dispatchers.IO) {
        queries.markAsSynced(sync_version = newVersion, id = id)
    }
}

private fun com.femexfut.db.TeamEntity.toDomain(): Team {
    return Team(
        id = id,
        ownerL1Id = owner_l1_id,
        tournamentId = tournament_id,
        name = name,
        shortName = short_name,
        logoUrl = logo_url,
        colors = colors,
        dtUserId = dt_user_id,
        dtName = dt_name,
        syncVersion = sync_version,
        syncStatus = try { SyncStatus.valueOf(sync_status) } catch (_: Exception) { SyncStatus.SYNCED },
        isDeleted = is_deleted == 1L
    )
}
