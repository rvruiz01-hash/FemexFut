package com.femexfut.data.repository

import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchEvent
import kotlinx.coroutines.flow.Flow

interface MatchRepository {
    fun getMatches(tenantId: String, tournamentId: String? = null): Flow<List<Match>>
    fun getMatchById(id: String): Flow<Match?>
    fun getMatchEvents(matchId: String): Flow<List<MatchEvent>>
    suspend fun insertMatch(match: Match)
    suspend fun updateMatch(match: Match)
    suspend fun insertMatchEvent(event: MatchEvent)
    suspend fun getPendingSyncMatches(): List<Match>
    suspend fun getPendingSyncEvents(): List<MatchEvent>
    suspend fun markMatchAsSynced(id: String, newVersion: Long)
    suspend fun markEventAsSynced(id: String, newVersion: Long)
}
