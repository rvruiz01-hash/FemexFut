package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

/**
 * Cédula arbitral por partido. 1:1 con match.
 *
 *  - PENDING: recién creada, sin actividad
 *  - IN_REVIEW: árbitro está cargando eventos
 *  - CLOSED: árbitro firmó y cerró (en D-2 con firmas, por ahora sin)
 *  - DEFAULT: partido no se jugó; defaultReason explica el motivo
 */
@Serializable
data class RefereeSheet(
    val id: String,
    val matchId: String,
    val status: RefereeSheetStatus = RefereeSheetStatus.PENDING,
    val defaultReason: String? = null,
    val summaryNotes: String? = null,
    val pdfUrl: String? = null,
    val signatureReferee: String? = null,
    val signatureHomeCaptain: String? = null,
    val signatureAwayCaptain: String? = null,
    val captainHomePlayerId: String? = null,
    val captainAwayPlayerId: String? = null,
    val closedBy: String? = null,
    val closedAt: String? = null,
    val adminModifiedBy: String? = null,
    val adminModifiedAt: String? = null,
    val lastModifiedBy: String? = null,
    val lastModifiedAt: String? = null,
    val events: List<RefereeEvent> = emptyList(),
    val syncVersion: Long = 1
)

@Serializable
enum class RefereeSheetStatus { PENDING, IN_REVIEW, CLOSED, DEFAULT }

@Serializable
enum class RefereeEventType {
    GOAL, YELLOW_CARD, RED_CARD, SECOND_YELLOW, SUBSTITUTION, INJURY,
    OWN_GOAL, PENALTY_SCORED, PENALTY_MISSED
}

@Serializable
enum class GoalType { NORMAL, PENALTY, OWN_GOAL }

@Serializable
data class RefereeEvent(
    val id: String,
    val matchId: String,
    val type: String,                 // RefereeEventType.name — mantenido como String para tolerar tipos legacy
    val teamId: String,
    val playerId: String? = null,
    val minute: Int,
    val half: Int? = null,            // 1=1T 2=2T 3=ET1 4=ET2
    val extraPlayerId: String? = null,
    val reason: String? = null,
    val goalType: String? = null,
    val extraData: String = "{}",
    val createdBy: String? = null,
    val createdAt: String
)
