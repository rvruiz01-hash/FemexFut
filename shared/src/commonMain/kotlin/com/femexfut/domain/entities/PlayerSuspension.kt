package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class PlayerSuspension(
    val id: String,
    val playerId: String,
    val playerName: String,
    val teamId: String,
    val teamName: String,
    val reason: String,
    val startsAt: String,                  // ISO date (YYYY-MM-DD)
    val endsAt: String? = null,
    val matchesCount: Int? = null,
    val matchesRemaining: Int? = null,
    val isActive: Boolean,
    val deactivatedAt: String? = null,
    val deactivationReason: DeactivationReason? = null,
    val createdAt: String,
    val createdBy: String? = null,
    val syncVersion: Long = 1
)

@Serializable
enum class DeactivationReason {
    EXPIRED,
    MATCHES_COMPLETED,
    CANCELLED
}
