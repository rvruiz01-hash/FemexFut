package com.femexfut.data.repository.impl

import com.femexfut.data.repository.RefereeSheetRepository
import com.femexfut.domain.entities.RefereeEvent
import com.femexfut.domain.entities.RefereeSheet
import com.femexfut.network.CloseRefereeSheetDto
import com.femexfut.network.DefaultRefereeSheetDto
import com.femexfut.network.NetworkResult
import com.femexfut.network.RefereeEventRequestDto
import com.femexfut.network.RefereeSheetApi
import com.femexfut.network.SaveSignaturesRequestDto
import com.femexfut.network.UpdateRefereeSheetDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * HTTP-only repository for referee sheet (cédula arbitral). Each mutation
 * emits to refreshTrigger so active flows re-fetch.
 */
class RefereeSheetRepositoryImpl(
    private val api: RefereeSheetApi
) : RefereeSheetRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun getSheet(matchId: String): Flow<RefereeSheet> {
        return refreshTrigger.onStart { emit(Unit) }.map {
            when (val r = api.getByMatch(matchId)) {
                is NetworkResult.Success -> r.data
                is NetworkResult.Error -> throw RuntimeException(r.message)
                is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
            }
        }
    }

    override suspend fun update(
        matchId: String,
        summaryNotes: String?,
        captainHomePlayerId: String?,
        captainAwayPlayerId: String?
    ): RefereeSheet {
        return when (val r = api.update(matchId, UpdateRefereeSheetDto(summaryNotes, captainHomePlayerId, captainAwayPlayerId))) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun close(
        matchId: String,
        summaryNotes: String?,
        captainHomePlayerId: String?,
        captainAwayPlayerId: String?,
        signatureReferee: String?,
        signatureHomeCaptain: String?,
        signatureAwayCaptain: String?
    ): RefereeSheet {
        val body = CloseRefereeSheetDto(
            summaryNotes, captainHomePlayerId, captainAwayPlayerId,
            signatureReferee, signatureHomeCaptain, signatureAwayCaptain
        )
        return when (val r = api.close(matchId, body)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun saveSignatures(
        matchId: String,
        signatureReferee: String?,
        signatureHomeCaptain: String?,
        signatureAwayCaptain: String?
    ): RefereeSheet {
        val body = SaveSignaturesRequestDto(signatureReferee, signatureHomeCaptain, signatureAwayCaptain)
        return when (val r = api.saveSignatures(matchId, body)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun markDefault(matchId: String, reason: String): RefereeSheet {
        return when (val r = api.markDefault(matchId, DefaultRefereeSheetDto(reason))) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun reopen(matchId: String): RefereeSheet {
        return when (val r = api.reopen(matchId)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun addEvent(matchId: String, body: RefereeEventRequestDto): RefereeEvent {
        return when (val r = api.addEvent(matchId, body)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun updateEvent(matchId: String, eventId: String, body: RefereeEventRequestDto): RefereeEvent {
        return when (val r = api.updateEvent(matchId, eventId, body)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit); r.data }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }

    override suspend fun deleteEvent(matchId: String, eventId: String) {
        when (val r = api.deleteEvent(matchId, eventId)) {
            is NetworkResult.Success -> { refreshTrigger.tryEmit(Unit) }
            is NetworkResult.Error -> throw RuntimeException(r.message)
            is NetworkResult.Loading -> throw IllegalStateException("Unexpected Loading")
        }
    }
}
