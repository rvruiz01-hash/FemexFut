package com.femexfut.data.repository

import com.femexfut.domain.entities.LineupPlayerEntry
import com.femexfut.domain.entities.LineupStaffEntry
import com.femexfut.domain.entities.MatchLineup
import com.femexfut.domain.entities.MatchLineupStatus
import kotlinx.coroutines.flow.Flow

interface MatchLineupRepository {
    /** Lista las alineaciones de ambos equipos del partido. */
    fun getLineupsByMatch(matchId: String): Flow<List<MatchLineup>>

    /** Devuelve la alineación de un team para el match (DRAFT vacío si no existe). */
    fun getLineupForTeam(matchId: String, teamId: String): Flow<MatchLineup>

    /** Upsert. Reemplaza completamente players + staff. */
    suspend fun saveLineup(
        matchId: String,
        teamId: String,
        status: MatchLineupStatus,
        captainPlayerId: String?,
        goalkeeperPlayerId: String?,
        players: List<LineupPlayerEntry>,
        staff: List<LineupStaffEntry>
    ): MatchLineup
}
