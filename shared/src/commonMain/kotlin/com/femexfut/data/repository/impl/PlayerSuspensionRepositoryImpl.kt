package com.femexfut.data.repository.impl

import com.femexfut.data.repository.PlayerSuspensionRepository
import com.femexfut.domain.entities.PlayerSuspension
import com.femexfut.network.NetworkResult
import com.femexfut.network.PlayerSuspensionApi
import com.femexfut.network.PlayerSuspensionCreateDto
import com.femexfut.network.PlayerSuspensionUpdateDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

class PlayerSuspensionRepositoryImpl(
    private val api: PlayerSuspensionApi
) : PlayerSuspensionRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun observe(activeOnly: Boolean?, teamId: String?): Flow<List<PlayerSuspension>> {
        return refreshTrigger.onStart { emit(Unit) }.map {
            when (val r = api.list(activeOnly = activeOnly, teamId = teamId)) {
                is NetworkResult.Success -> r.data
                is NetworkResult.Error -> throw RuntimeException(r.message)
                is NetworkResult.Loading -> emptyList()
            }
        }
    }

    override suspend fun list(activeOnly: Boolean?, playerId: String?, teamId: String?): List<PlayerSuspension> {
        return when (val r = api.list(activeOnly, playerId, teamId)) {
            is NetworkResult.Success -> r.data
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> emptyList()
        }
    }

    override suspend fun create(playerId: String, reason: String, startsAt: String, endsAt: String?, matchesCount: Int?): PlayerSuspension {
        val dto = PlayerSuspensionCreateDto(playerId, reason, startsAt, endsAt, matchesCount)
        return when (val r = api.create(dto)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun update(id: String, reason: String, startsAt: String, endsAt: String?, matchesCount: Int?, matchesRemaining: Int?): PlayerSuspension {
        val dto = PlayerSuspensionUpdateDto(reason, startsAt, endsAt, matchesCount, matchesRemaining)
        return when (val r = api.update(id, dto)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun cancel(id: String) {
        when (val r = api.cancel(id)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }
}
