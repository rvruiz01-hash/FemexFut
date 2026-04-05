package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class Team(
    val id: String,
    val tenantId: String,
    val name: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val delegateId: String? = null,
    val isActive: Boolean = true,
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false
)
