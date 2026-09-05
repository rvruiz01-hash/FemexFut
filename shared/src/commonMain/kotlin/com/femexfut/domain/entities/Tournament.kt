package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class Tournament(
    val id: String,
    val ownerL1Id: String,
    val name: String,
    val format: TournamentFormat = TournamentFormat.LEAGUE,
    val status: TournamentStatus = TournamentStatus.DRAFT,
    val startDate: String? = null,
    val endDate: String? = null,
    val rules: String = "{}",
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false,
    val matchCount: Int = 0,
    // V3: defaults de formato heredados por los partidos del torneo.
    val startersPerTeam: Int? = 11,
    val substitutions: String = "3",
    val periodMinutes: Int = 45,
    // V4: lineup format defaults heredados por los partidos del torneo.
    val substitutesCount: Int? = 7,
    val requiresBackupGoalkeeper: Boolean = true,
    val minStaffCount: Int = 1
)

@Serializable
enum class TournamentFormat {
    LEAGUE, KNOCKOUT, GROUP_STAGE
}

@Serializable
enum class TournamentStatus {
    DRAFT, ACTIVE, FINISHED, CANCELLED
}
