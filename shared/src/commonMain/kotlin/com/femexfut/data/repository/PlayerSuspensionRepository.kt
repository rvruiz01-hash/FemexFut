package com.femexfut.data.repository

import com.femexfut.domain.entities.PlayerSuspension
import kotlinx.coroutines.flow.Flow

interface PlayerSuspensionRepository {
    fun observe(activeOnly: Boolean? = null, teamId: String? = null): Flow<List<PlayerSuspension>>
    suspend fun list(activeOnly: Boolean? = null, playerId: String? = null, teamId: String? = null): List<PlayerSuspension>
    suspend fun create(playerId: String, reason: String, startsAt: String, endsAt: String?, matchesCount: Int?): PlayerSuspension
    suspend fun update(id: String, reason: String, startsAt: String, endsAt: String?, matchesCount: Int?, matchesRemaining: Int?): PlayerSuspension
    suspend fun cancel(id: String)
}
