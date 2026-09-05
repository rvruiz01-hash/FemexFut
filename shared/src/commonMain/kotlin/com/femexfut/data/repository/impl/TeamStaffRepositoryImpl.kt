package com.femexfut.data.repository.impl

import com.femexfut.data.repository.TeamStaffRepository
import com.femexfut.domain.entities.TeamStaff
import com.femexfut.domain.entities.TeamStaffRole
import com.femexfut.network.NetworkResult
import com.femexfut.network.TeamStaffApi
import com.femexfut.network.TeamStaffRequestDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Phase 1 (HTTP-only): mismo patrón que PlayerRepositoryImpl. Cualquier write
 * dispara refreshTrigger y los flows activos re-fetchean.
 */
class TeamStaffRepositoryImpl(
    private val api: TeamStaffApi
) : TeamStaffRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun getStaffByTeam(teamId: String): Flow<List<TeamStaff>> {
        return refreshTrigger.onStart { emit(Unit) }.map {
            when (val r = api.list(teamId)) {
                is NetworkResult.Success -> r.data
                is NetworkResult.Error -> throw RuntimeException(r.message)
                is NetworkResult.Loading -> emptyList()
            }
        }
    }

    override suspend fun createStaff(
        teamId: String,
        name: String,
        role: TeamStaffRole,
        photoUrl: String?
    ): TeamStaff {
        val req = TeamStaffRequestDto(name = name, role = role.name, photoUrl = photoUrl)
        return when (val r = api.create(teamId, req)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from createStaff")
        }
    }

    override suspend fun updateStaff(
        teamId: String,
        id: String,
        name: String,
        role: TeamStaffRole,
        photoUrl: String?
    ): TeamStaff {
        val req = TeamStaffRequestDto(name = name, role = role.name, photoUrl = photoUrl)
        return when (val r = api.update(teamId, id, req)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading from updateStaff")
        }
    }

    override suspend fun deleteStaff(teamId: String, id: String) {
        when (val r = api.delete(teamId, id)) {
            is NetworkResult.Success -> refreshTrigger.tryEmit(Unit)
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }
}
