package com.femexfut.data.repository.impl

import com.femexfut.data.repository.MatchRepository
import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchEvent
import com.femexfut.network.CreateMatchRequest
import com.femexfut.network.UpdateMatchRequest
import com.femexfut.network.MatchApi
import com.femexfut.network.NetworkResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Phase 1 implementation: HTTP-only, no local cache.
 *
 * Reactive UX is achieved with a [refreshTrigger]: any write fires the trigger
 * and any active [getMatches] flow re-fetches from the backend. The first
 * subscription emits an initial fetch via [onStart].
 *
 * Phase 2 will replace this with an offline-first impl that combines
 * MatchLocalDataSource (reactive SQLDelight) with this same [MatchApi]
 * plus a SyncManager queue.
 */
class MatchRepositoryImpl(
    private val matchApi: MatchApi
) : MatchRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun getMatches(tenantId: String, tournamentId: String?): Flow<List<Match>> {
        return refreshTrigger
            .onStart { emit(Unit) }
            .map {
                when (val result = matchApi.getMatches(tournamentId)) {
                    is NetworkResult.Success -> result.data
                    is NetworkResult.Error -> throw RuntimeException(result.message)
                    is NetworkResult.Loading -> emptyList()
                }
            }
    }

    override fun getMatchById(id: String): Flow<Match?> {
        // Not used by current UI; will be wired when a detail screen lands.
        return flowOf(null)
    }

    override fun getMatchEvents(matchId: String): Flow<List<MatchEvent>> {
        // Not used by current UI; events will be loaded from a detail screen.
        return flowOf(emptyList())
    }

    override suspend fun createMatch(
        tournamentId: String,
        homeTeamId: String,
        awayTeamId: String,
        matchDate: String,
        matchday: Int?
    ): Match {
        val request = CreateMatchRequest(
            tournamentId = tournamentId,
            homeTeamId = homeTeamId,
            awayTeamId = awayTeamId,
            matchDate = matchDate,
            matchday = matchday
        )
        return when (val result = matchApi.createMatch(request)) {
            is NetworkResult.Success -> {
                refreshTrigger.tryEmit(Unit)
                result.data
            }
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from createMatch")
        }
    }

    override suspend fun insertMatch(match: Match) {
        // Used by SyncManager in Phase 1 as a no-op bridge.
        // Phase 2 will route this to MatchLocalDataSource.upsert.
        createMatch(
            tournamentId = match.tournamentId,
            homeTeamId = match.homeTeamId,
            awayTeamId = match.awayTeamId,
            matchDate = match.matchDate,
            matchday = match.matchday
        )
    }

    override suspend fun updateMatch(match: Match) {
        val request = UpdateMatchRequest(
            matchDate = match.matchDate,
            matchday = match.matchday,
            status = match.status.name,
            homeScore = match.homeScore,
            awayScore = match.awayScore
        )
        when (val result = matchApi.updateMatch(match.id, request)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    override suspend fun deleteMatch(id: String) {
        when (val result = matchApi.deleteMatch(id)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(result.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    override suspend fun insertMatchEvent(event: MatchEvent) {
        // Backend has POST /matches/{id}/events — not wired yet in Phase 1.
        // Will be implemented when the live match flow lands.
    }

    override fun refresh() {
        refreshTrigger.tryEmit(Unit)
    }

    override suspend fun getPendingSyncMatches(): List<Match> = emptyList()

    override suspend fun getPendingSyncEvents(): List<MatchEvent> = emptyList()

    override suspend fun markMatchAsSynced(id: String, newVersion: Long) {
        // No-op in Phase 1 (no local cache to mark).
    }

    override suspend fun markEventAsSynced(id: String, newVersion: Long) {
        // No-op in Phase 1 (no local cache to mark).
    }
}
