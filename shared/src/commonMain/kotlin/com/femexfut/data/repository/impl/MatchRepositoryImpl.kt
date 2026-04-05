package com.femexfut.data.repository.impl

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.femexfut.data.repository.MatchRepository
import com.femexfut.db.FemexFutDatabase
import com.femexfut.domain.entities.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock

class MatchRepositoryImpl(
    private val database: FemexFutDatabase
) : MatchRepository {

    private val matchQueries get() = database.matchQueries

    override fun getMatches(tenantId: String, tournamentId: String?): Flow<List<Match>> {
        val query = if (tournamentId != null) {
            matchQueries.getMatchesByTournament(tournamentId)
        } else {
            matchQueries.getMatchesByTenant(tenantId)
        }
        return query
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }
    }

    override fun getMatchById(id: String): Flow<Match?> {
        return matchQueries.getMatchById(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { it?.toDomain() }
    }

    override fun getMatchEvents(matchId: String): Flow<List<MatchEvent>> {
        return matchQueries.getEventsByMatch(matchId)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toDomain() } }
    }

    override suspend fun insertMatch(match: Match) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        matchQueries.insertMatch(
            id = match.id,
            tenant_id = match.tenantId,
            tournament_id = match.tournamentId,
            home_team_id = match.homeTeamId,
            away_team_id = match.awayTeamId,
            referee_id = match.refereeId,
            venue_id = match.venueId,
            match_date = match.matchDate,
            home_score = match.homeScore.toLong(),
            away_score = match.awayScore.toLong(),
            status = match.status.name,
            matchday = match.matchday?.toLong(),
            notes = match.notes,
            created_at = now,
            updated_at = now,
            sync_version = match.syncVersion,
            sync_status = match.syncStatus.name,
            last_modified_at = now,
            last_modified_by = null,
            is_deleted = if (match.isDeleted) 1L else 0L
        )
    }

    override suspend fun updateMatch(match: Match) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        matchQueries.updateMatchScore(
            home_score = match.homeScore.toLong(),
            away_score = match.awayScore.toLong(),
            status = match.status.name,
            updated_at = now,
            last_modified_at = now,
            last_modified_by = null,
            id = match.id
        )
    }

    override suspend fun insertMatchEvent(event: MatchEvent) = withContext(Dispatchers.IO) {
        val now = Clock.System.now().toString()
        matchQueries.insertEvent(
            id = event.id,
            match_id = event.matchId,
            type = event.type.name,
            player_id = event.playerId,
            team_id = event.teamId,
            minute = event.minute.toLong(),
            extra_data = event.extraData,
            created_at = now,
            updated_at = now,
            sync_version = event.syncVersion,
            sync_status = event.syncStatus.name,
            last_modified_at = now,
            last_modified_by = null,
            is_deleted = if (event.isDeleted) 1L else 0L
        )
    }

    override suspend fun getPendingSyncMatches(): List<Match> = withContext(Dispatchers.IO) {
        matchQueries.getPendingSyncMatches().executeAsList().map { it.toDomain() }
    }

    override suspend fun getPendingSyncEvents(): List<MatchEvent> = withContext(Dispatchers.IO) {
        matchQueries.getPendingSyncEvents().executeAsList().map { it.toDomain() }
    }

    override suspend fun markMatchAsSynced(id: String, newVersion: Long) = withContext(Dispatchers.IO) {
        matchQueries.markMatchAsSynced(sync_version = newVersion, id = id)
    }

    override suspend fun markEventAsSynced(id: String, newVersion: Long) = withContext(Dispatchers.IO) {
        matchQueries.markEventAsSynced(sync_version = newVersion, id = id)
    }
}

private fun com.femexfut.db.MatchEntity.toDomain(): Match {
    return Match(
        id = id,
        tenantId = tenant_id,
        tournamentId = tournament_id,
        homeTeamId = home_team_id,
        awayTeamId = away_team_id,
        refereeId = referee_id,
        venueId = venue_id,
        matchDate = match_date,
        homeScore = home_score.toInt(),
        awayScore = away_score.toInt(),
        status = try { MatchStatus.valueOf(status) } catch (_: Exception) { MatchStatus.SCHEDULED },
        matchday = matchday?.toInt(),
        notes = notes,
        syncVersion = sync_version,
        syncStatus = try { SyncStatus.valueOf(sync_status) } catch (_: Exception) { SyncStatus.SYNCED },
        isDeleted = is_deleted == 1L
    )
}

private fun com.femexfut.db.MatchEventEntity.toDomain(): MatchEvent {
    return MatchEvent(
        id = id,
        matchId = match_id,
        type = try { EventType.valueOf(type) } catch (_: Exception) { EventType.GOAL },
        playerId = player_id,
        teamId = team_id,
        minute = minute.toInt(),
        extraData = extra_data,
        syncVersion = sync_version,
        syncStatus = try { SyncStatus.valueOf(sync_status) } catch (_: Exception) { SyncStatus.SYNCED },
        isDeleted = is_deleted == 1L
    )
}
