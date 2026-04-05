package com.femexfut.data.repository

import com.femexfut.domain.entities.Tournament
import kotlinx.coroutines.flow.Flow

interface TournamentRepository {
    fun getTournaments(tenantId: String): Flow<List<Tournament>>
    fun getTournamentById(id: String): Flow<Tournament?>
    suspend fun insertTournament(tournament: Tournament)
    suspend fun updateTournament(tournament: Tournament)
    suspend fun deleteTournament(id: String)
    suspend fun getPendingSyncTournaments(): List<Tournament>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
