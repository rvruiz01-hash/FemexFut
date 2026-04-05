package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class Tenant(
    val id: String,
    val name: String,
    val slug: String,
    val logoUrl: String? = null,
    val config: String = "{}",
    val isActive: Boolean = true,
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false
)
