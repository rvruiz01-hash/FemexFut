package com.femexfut.data.repository.impl

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.femexfut.data.repository.TeamRepository
import com.femexfut.db.FemexFutDatabase
import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Team
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock

class TeamRepositoryImpl(
    private val database: FemexFutDatabase
) : TeamRepository {

    private val queries get() = database.teamQueries

    override fun getTeams(tenantId: String): Flow<List<Team>> {
        return queries.getTeamsByTenant(tenantId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }
    }

    override fun getTeamById(id: String): Flow<Team?> {
        return queries.getTeamById(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it?.toDomain() }
    }

    override suspend fun insertTeam(team: Team) = withContext(Dispatchers.IO) {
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

    override suspend fun updateTeam(team: Team) = withContext(Dispatchers.IO) {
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

    override suspend fun deleteTeam(id: String) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.deleteTeam(updated_at = now, last_modified_at = now, id = id)
    }

    override suspend fun getPendingSyncTeams(): List<Team> = withContext(Dispatchers.IO) {
        queries.getPendingSync().executeAsList().map { it.toDomain() }
    }

    override suspend fun markAsSynced(id: String, newVersion: Long) = withContext(Dispatchers.IO) {
        queries.markAsSynced(sync_version = newVersion, id = id)
    }
}

// Extension to map SQLDelight generated entity to domain model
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
