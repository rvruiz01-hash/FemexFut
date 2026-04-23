package com.femexfut.data.repository

import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchEvent
import kotlinx.coroutines.flow.Flow

interface MatchRepository {
    fun getMatches(tenantId: String, tournamentId: String? = null): Flow<List<Match>>
    fun getMatchById(id: String): Flow<Match?>
    fun getMatchEvents(matchId: String): Flow<List<MatchEvent>>

    /**
     * Creates a match via the backend. Backend generates the UUID.
     * Returns the created entity with homeTeamName/awayTeamName resolved.
     */
    suspend fun createMatch(
        tournamentId: String,
        homeTeamId: String,
        awayTeamId: String,
        matchDate: String,
        matchday: Int? = null
    ): Match

    /** Forces a re-fetch from the server. Used by pull-to-refresh. */
    fun refresh()

    suspend fun insertMatch(match: Match)
    suspend fun updateMatch(match: Match)
    suspend fun deleteMatch(id: String)
    suspend fun insertMatchEvent(event: MatchEvent)
    suspend fun getPendingSyncMatches(): List<Match>
    suspend fun getPendingSyncEvents(): List<MatchEvent>
    suspend fun markMatchAsSynced(id: String, newVersion: Long)
    suspend fun markEventAsSynced(id: String, newVersion: Long)
}
