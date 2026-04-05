package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
enum class SyncStatus {
    SYNCED,
    PENDING,
    CONFLICT
}
