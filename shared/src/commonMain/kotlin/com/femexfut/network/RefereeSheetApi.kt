package com.femexfut.network

import com.femexfut.domain.entities.RefereeEvent
import com.femexfut.domain.entities.RefereeSheet
import com.femexfut.domain.entities.RefereeSheetStatus
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class RefereeEventDto(
    val id: String,
    val matchId: String,
    val type: String,
    val teamId: String,
    val playerId: String? = null,
    val minute: Int,
    val half: Int? = null,
    val extraPlayerId: String? = null,
    val reason: String? = null,
    val goalType: String? = null,
    val extraData: String = "{}",
    val createdBy: String? = null,
    val createdAt: String
)

@Serializable
data class RefereeEventRequestDto(
    val type: String,
    val teamId: String,
    val playerId: String? = null,
    val minute: Int,
    val half: Int? = null,
    val extraPlayerId: String? = null,
    val reason: String? = null,
    val goalType: String? = null,
    val extraData: String? = "{}"
)

@Serializable
data class RefereeSheetDto(
    val id: String,
    val matchId: String,
    val status: String,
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
    val events: List<RefereeEventDto> = emptyList(),
    val syncVersion: Long = 1
)

@Serializable
data class UpdateRefereeSheetDto(
    val summaryNotes: String? = null,
    val captainHomePlayerId: String? = null,
    val captainAwayPlayerId: String? = null
)

@Serializable
data class CloseRefereeSheetDto(
    val summaryNotes: String? = null,
    val captainHomePlayerId: String? = null,
    val captainAwayPlayerId: String? = null,
    val signatureReferee: String? = null,
    val signatureHomeCaptain: String? = null,
    val signatureAwayCaptain: String? = null
)

@Serializable
data class DefaultRefereeSheetDto(val defaultReason: String)

@Serializable
data class SaveSignaturesRequestDto(
    val signatureReferee: String? = null,
    val signatureHomeCaptain: String? = null,
    val signatureAwayCaptain: String? = null
)

class RefereeSheetApi(private val client: ApiClient) {

    suspend fun getByMatch(matchId: String): NetworkResult<RefereeSheet> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/matches/$matchId/referee-sheet")
        response.body<ApiResponse<RefereeSheetDto>>().toResult { it.toDomain() }
    }

    suspend fun update(matchId: String, body: UpdateRefereeSheetDto): NetworkResult<RefereeSheet> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/matches/$matchId/referee-sheet") {
            setBody(body)
        }
        response.body<ApiResponse<RefereeSheetDto>>().toResult { it.toDomain() }
    }

    suspend fun close(matchId: String, body: CloseRefereeSheetDto): NetworkResult<RefereeSheet> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/matches/$matchId/referee-sheet/close") {
            setBody(body)
        }
        response.body<ApiResponse<RefereeSheetDto>>().toResult { it.toDomain() }
    }

    suspend fun markDefault(matchId: String, body: DefaultRefereeSheetDto): NetworkResult<RefereeSheet> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/matches/$matchId/referee-sheet/default") {
            setBody(body)
        }
        response.body<ApiResponse<RefereeSheetDto>>().toResult { it.toDomain() }
    }

    suspend fun saveSignatures(matchId: String, body: SaveSignaturesRequestDto): NetworkResult<RefereeSheet> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/matches/$matchId/referee-sheet/signatures") {
            setBody(body)
        }
        response.body<ApiResponse<RefereeSheetDto>>().toResult { it.toDomain() }
    }

    suspend fun reopen(matchId: String): NetworkResult<RefereeSheet> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/matches/$matchId/referee-sheet/reopen") {
            setBody(emptyMap<String, String>())
        }
        response.body<ApiResponse<RefereeSheetDto>>().toResult { it.toDomain() }
    }

    suspend fun addEvent(matchId: String, body: RefereeEventRequestDto): NetworkResult<RefereeEvent> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/matches/$matchId/referee-sheet/events") {
            setBody(body)
        }
        response.body<ApiResponse<RefereeEventDto>>().toResult { it.toDomain() }
    }

    suspend fun updateEvent(matchId: String, eventId: String, body: RefereeEventRequestDto): NetworkResult<RefereeEvent> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/matches/$matchId/referee-sheet/events/$eventId") {
            setBody(body)
        }
        response.body<ApiResponse<RefereeEventDto>>().toResult { it.toDomain() }
    }

    suspend fun deleteEvent(matchId: String, eventId: String): NetworkResult<Unit> = safeCall {
        val response = client.httpClient.delete("${client.getBaseUrl()}/matches/$matchId/referee-sheet/events/$eventId")
        response.body<ApiResponse<String>>().toResult { }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private fun RefereeEventDto.toDomain(): RefereeEvent = RefereeEvent(
    id = id, matchId = matchId, type = type, teamId = teamId, playerId = playerId,
    minute = minute, half = half, extraPlayerId = extraPlayerId, reason = reason,
    goalType = goalType, extraData = extraData, createdBy = createdBy, createdAt = createdAt
)

private fun RefereeSheetDto.toDomain(): RefereeSheet = RefereeSheet(
    id = id, matchId = matchId,
    status = try { RefereeSheetStatus.valueOf(status) } catch (_: Exception) { RefereeSheetStatus.PENDING },
    defaultReason = defaultReason,
    summaryNotes = summaryNotes,
    pdfUrl = pdfUrl,
    signatureReferee = signatureReferee,
    signatureHomeCaptain = signatureHomeCaptain,
    signatureAwayCaptain = signatureAwayCaptain,
    captainHomePlayerId = captainHomePlayerId,
    captainAwayPlayerId = captainAwayPlayerId,
    closedBy = closedBy, closedAt = closedAt,
    adminModifiedBy = adminModifiedBy, adminModifiedAt = adminModifiedAt,
    lastModifiedBy = lastModifiedBy, lastModifiedAt = lastModifiedAt,
    events = events.map { it.toDomain() },
    syncVersion = syncVersion
)

private inline fun <DTO, T> ApiResponse<DTO>.toResult(transform: (DTO) -> T): NetworkResult<T> {
    return if (success && data != null) NetworkResult.Success(transform(data))
    else NetworkResult.Error(error ?: "Request failed")
}
