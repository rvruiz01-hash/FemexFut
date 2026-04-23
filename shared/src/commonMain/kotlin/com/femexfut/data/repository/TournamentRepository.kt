package com.femexfut.data.repository

import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import kotlinx.coroutines.flow.Flow

interface TournamentRepository {
    fun getTournaments(tenantId: String): Flow<List<Tournament>>
    fun getTournamentById(id: String): Flow<Tournament?>

    /**
     * Creates a tournament via the backend. Backend generates the UUID and
     * assigns the status DRAFT by default. Returns the created entity.
     */
    suspend fun createTournament(
        name: String,
        format: TournamentFormat,
        startDate: String? = null,
        endDate: String? = null
    ): Tournament

    suspend fun insertTournament(tournament: Tournament)
    suspend fun updateTournament(tournament: Tournament)
    suspend fun deleteTournament(id: String)
    suspend fun getPendingSyncTournaments(): List<Tournament>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
