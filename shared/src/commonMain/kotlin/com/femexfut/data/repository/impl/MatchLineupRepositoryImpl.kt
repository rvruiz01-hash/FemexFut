package com.femexfut.data.repository.impl

import com.femexfut.data.repository.MatchLineupRepository
import com.femexfut.domain.entities.LineupPlayerEntry
import com.femexfut.domain.entities.LineupStaffEntry
import com.femexfut.domain.entities.MatchLineup
import com.femexfut.domain.entities.MatchLineupStatus
import com.femexfut.network.LineupPlayerEntryDto
import com.femexfut.network.LineupStaffEntryDto
import com.femexfut.network.MatchLineupApi
import com.femexfut.network.MatchLineupRequestDto
import com.femexfut.network.NetworkResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Phase 1 (HTTP-only): mismo patrón que el resto. Cada save dispara
 * refreshTrigger y los flows activos re-fetchean.
 */
class MatchLineupRepositoryImpl(
    private val api: MatchLineupApi
) : MatchLineupRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun getLineupsByMatch(matchId: String): Flow<List<MatchLineup>> {
        return refreshTrigger.onStart { emit(Unit) }.map {
            when (val r = api.list(matchId)) {
                is NetworkResult.Success -> r.data
                is NetworkResult.Error -> throw RuntimeException(r.message)
                is NetworkResult.Loading -> emptyList()
            }
        }
    }

    override fun getLineupForTeam(matchId: String, teamId: String): Flow<MatchLineup> {
        return refreshTrigger.onStart { emit(Unit) }.map {
            when (val r = api.getForTeam(matchId, teamId)) {
                is NetworkResult.Success -> r.data
                is NetworkResult.Error -> throw RuntimeException(r.message)
                is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from getLineupForTeam")
            }
        }
    }

    override suspend fun saveLineup(
        matchId: String,
        teamId: String,
        status: MatchLineupStatus,
        captainPlayerId: String?,
        goalkeeperPlayerId: String?,
        players: List<LineupPlayerEntry>,
        staff: List<LineupStaffEntry>
    ): MatchLineup {
        val req = MatchLineupRequestDto(
            status = status.name,
            captainPlayerId = captainPlayerId,
            goalkeeperPlayerId = goalkeeperPlayerId,
            players = players.map {
                LineupPlayerEntryDto(
                    playerId = it.playerId,
                    role = it.role.name,
                    isBackupGoalkeeper = it.isBackupGoalkeeper
                )
            },
            staff = staff.map { LineupStaffEntryDto(teamStaffId = it.teamStaffId) }
        )
        return when (val r = api.save(matchId, teamId, req)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from saveLineup")
        }
    }
}
