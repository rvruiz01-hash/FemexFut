package com.femexfut.data.repository.impl

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.db.FemexFutDatabase
import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import com.femexfut.domain.entities.TournamentStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock

class TournamentRepositoryImpl(
    private val database: FemexFutDatabase
) : TournamentRepository {

    private val queries get() = database.tournamentQueries

    override fun getTournaments(tenantId: String): Flow<List<Tournament>> {
        return queries.getTournamentsByTenant(tenantId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }
    }

    override fun getTournamentById(id: String): Flow<Tournament?> {
        return queries.getTournamentById(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it?.toDomain() }
    }

    override suspend fun insertTournament(tournament: Tournament) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.insertTournament(
            id = tournament.id,
            tenant_id = tournament.tenantId,
            season_id = tournament.seasonId,
            name = tournament.name,
            format = tournament.format.name,
            status = tournament.status.name,
            start_date = tournament.startDate,
            end_date = tournament.endDate,
            rules = tournament.rules,
            created_at = now,
            updated_at = now,
            sync_version = tournament.syncVersion,
            sync_status = tournament.syncStatus.name,
            last_modified_at = now,
            last_modified_by = null,
            is_deleted = if (tournament.isDeleted) 1L else 0L
        )
    }

    override suspend fun updateTournament(tournament: Tournament) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.updateTournament(
            name = tournament.name,
            format = tournament.format.name,
            status = tournament.status.name,
            start_date = tournament.startDate,
            end_date = tournament.endDate,
            rules = tournament.rules,
            updated_at = now,
            sync_version = tournament.syncVersion + 1,
            last_modified_at = now,
            last_modified_by = null,
            id = tournament.id
        )
    }

    override suspend fun deleteTournament(id: String) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        queries.deleteTournament(updated_at = now, last_modified_at = now, id = id)
    }

    override suspend fun getPendingSyncTournaments(): List<Tournament> = withContext(Dispatchers.IO) {
        queries.getPendingSync().executeAsList().map { it.toDomain() }
    }

    override suspend fun markAsSynced(id: String, newVersion: Long) = withContext(Dispatchers.IO) {
        queries.markAsSynced(sync_version = newVersion, id = id)
    }
}

private fun com.femexfut.db.TournamentEntity.toDomain(): Tournament {
    return Tournament(
        id = id,
        tenantId = tenant_id,
        seasonId = season_id,
        name = name,
        format = try { TournamentFormat.valueOf(format) } catch (_: Exception) { TournamentFormat.LEAGUE },
        status = try { TournamentStatus.valueOf(status) } catch (_: Exception) { TournamentStatus.DRAFT },
        startDate = start_date,
        endDate = end_date,
        rules = rules,
        syncVersion = sync_version,
        syncStatus = try { SyncStatus.valueOf(sync_status) } catch (_: Exception) { SyncStatus.SYNCED },
        isDeleted = is_deleted == 1L
    )
}
