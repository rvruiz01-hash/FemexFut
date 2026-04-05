package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class Player(
    val id: String,
    val tenantId: String,
    val teamId: String,
    val name: String,
    val jerseyNumber: Int? = null,
    val position: PlayerPosition,
    val birthDate: String? = null,
    val photoUrl: String? = null,
    val curp: String? = null,
    val isActive: Boolean = true,
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false
)

@Serializable
enum class PlayerPosition {
    GK, DEF, MID, FWD
}
