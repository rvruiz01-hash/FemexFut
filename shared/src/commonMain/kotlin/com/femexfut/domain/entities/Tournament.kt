package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class Tournament(
    val id: String,
    val tenantId: String,
    val seasonId: String? = null,
    val name: String,
    val format: TournamentFormat = TournamentFormat.LEAGUE,
    val status: TournamentStatus = TournamentStatus.DRAFT,
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}",
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false
)

@Serializable
enum class TournamentFormat {
    LEAGUE, KNOCKOUT, GROUP_STAGE
}

@Serializable
enum class TournamentStatus {
    DRAFT, ACTIVE, FINISHED, CANCELLED
}

@Serializable
data class Season(
    val id: String,
    val tenantId: String,
    val name: String,
    val startDate: String? = null,
    val endDate: String? = null,
    val isActive: Boolean = true
)
