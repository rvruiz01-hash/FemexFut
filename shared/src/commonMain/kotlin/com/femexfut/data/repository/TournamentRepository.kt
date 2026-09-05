package com.femexfut.data.repository

import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import kotlinx.coroutines.flow.Flow

interface TournamentRepository {
    fun getTournaments(ownerL1Id: String): Flow<List<Tournament>>
    fun getTournamentById(id: String): Flow<Tournament?>

    suspend fun createTournament(
        name: String,
        format: TournamentFormat,
        startDate: String? = null,
        endDate: String? = null,
        startersPerTeam: Int? = 11,
        substitutions: String = "3",
        periodMinutes: Int = 45,
        substitutesCount: Int? = 7,
        requiresBackupGoalkeeper: Boolean = true,
        minStaffCount: Int = 1
    ): Tournament

    suspend fun insertTournament(tournament: Tournament)
    suspend fun updateTournament(tournament: Tournament)
    suspend fun deleteTournament(id: String)

    /**
     * Genera fixtures round-robin. Devuelve cuántos partidos se crearon.
     * Los 3 valores override (V3) son opcionales: si null, se heredan los
     * defaults guardados en el torneo. Si se pasan, sobrescriben para todos
     * los partidos generados.
     */
    suspend fun generateFixtures(
        tournamentId: String,
        doubleRound: Boolean = true,
        startersPerTeam: Int? = null,
        substitutions: String? = null,
        periodMinutes: Int? = null,
        substitutesCount: Int? = null,
        requiresBackupGoalkeeper: Boolean? = null,
        minStaffCount: Int? = null
    ): Int

    suspend fun getPendingSyncTournaments(): List<Tournament>
    suspend fun markAsSynced(id: String, newVersion: Long)
}
