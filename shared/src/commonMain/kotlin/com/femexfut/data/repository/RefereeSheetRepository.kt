package com.femexfut.data.repository

import com.femexfut.domain.entities.RefereeEvent
import com.femexfut.domain.entities.RefereeSheet
import com.femexfut.network.RefereeEventRequestDto
import kotlinx.coroutines.flow.Flow

interface RefereeSheetRepository {
    fun getSheet(matchId: String): Flow<RefereeSheet>
    suspend fun update(matchId: String, summaryNotes: String?, captainHomePlayerId: String?, captainAwayPlayerId: String?): RefereeSheet
    suspend fun close(
        matchId: String,
        summaryNotes: String?,
        captainHomePlayerId: String?,
        captainAwayPlayerId: String?,
        signatureReferee: String? = null,
        signatureHomeCaptain: String? = null,
        signatureAwayCaptain: String? = null
    ): RefereeSheet
    suspend fun saveSignatures(
        matchId: String,
        signatureReferee: String?,
        signatureHomeCaptain: String?,
        signatureAwayCaptain: String?
    ): RefereeSheet
    suspend fun markDefault(matchId: String, reason: String): RefereeSheet
    suspend fun reopen(matchId: String): RefereeSheet
    suspend fun addEvent(matchId: String, body: RefereeEventRequestDto): RefereeEvent
    suspend fun updateEvent(matchId: String, eventId: String, body: RefereeEventRequestDto): RefereeEvent
    suspend fun deleteEvent(matchId: String, eventId: String)
}
