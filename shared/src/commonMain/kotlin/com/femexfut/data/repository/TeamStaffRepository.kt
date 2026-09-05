package com.femexfut.data.repository

import com.femexfut.domain.entities.TeamStaff
import com.femexfut.domain.entities.TeamStaffRole
import kotlinx.coroutines.flow.Flow

interface TeamStaffRepository {
    fun getStaffByTeam(teamId: String): Flow<List<TeamStaff>>

    suspend fun createStaff(
        teamId: String,
        name: String,
        role: TeamStaffRole,
        photoUrl: String? = null
    ): TeamStaff

    suspend fun updateStaff(
        teamId: String,
        id: String,
        name: String,
        role: TeamStaffRole,
        photoUrl: String? = null
    ): TeamStaff

    suspend fun deleteStaff(teamId: String, id: String)
}
