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
 * Local cache for Team backed by SQLDelight.
 *
 * Phase 1 (current): NOT wired into the active TeamRepository. Kept for reference
 * and to preserve the offline-first infrastructure (sync columns, queries) that
 * Phase 2 will activate.
 *
 * Phase 2 (planned): TeamRepositoryImpl will combine this with TeamApi to provide
 * offline-first reads (observe local), queued writes (insert local PENDING +
 * enqueue), and reactive UI updates when the SyncManager pulls server changes.
 */
class TeamLocalDataSource(
    private val database: FemexFutDatabase
) {
    private val queries get() = database.teamQueries

    fun observeTeams(tenantId: String): Flow<List<Team>> {
        return queries.getTeamsByTenant(tenantId)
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
            tenant_id = team.tenantId,
            name = team.name,
            short_name = team.shortName,
            logo_url = team.logoUrl,
            colors = team.colors,
            delegate_id = team.delegateId,
            is_active = if (team.isActive) 1L else 0L,
            created_at = now,
            updated_at = now,
            sync_version = team.syncVersion,
            sync_status = team.syncStatus.name,
            last_modified_at = now,
            last_modified_by = team.delegateId,
            is_deleted = if (team.isDeleted) 1L else 0L
        )
    }

    suspend fun update(team: Team) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.updateTeam(
            name = team.name,
            short_name = team.shortName,
            logo_url = team.logoUrl,
            colors = team.colors,
            delegate_id = team.delegateId,
            is_active = if (team.isActive) 1L else 0L,
            updated_at = now,
            sync_version = team.syncVersion + 1,
            last_modified_at = now,
            last_modified_by = team.delegateId,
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
        tenantId = tenant_id,
        name = name,
        shortName = short_name,
        logoUrl = logo_url,
        colors = colors,
        delegateId = delegate_id,
        isActive = is_active == 1L,
        syncVersion = sync_version,
        syncStatus = try { SyncStatus.valueOf(sync_status) } catch (_: Exception) { SyncStatus.SYNCED },
        isDeleted = is_deleted == 1L
    )
}
