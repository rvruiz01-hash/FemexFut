package com.femexfut.network

import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class SyncPushRequest(
    val table: String,
    val operations: List<SyncOperationDto>
)

@Serializable
data class SyncOperationDto(
    val type: String,      // "upsert" or "delete"
    val id: String,
    val data: String,      // JSON string of the entity
    val clientVersion: Long
)

@Serializable
data class SyncPullResponseDto(
    val table: String,
    val changes: List<String>,   // JSON strings of changed entities
    val latestVersion: Long
)

@Serializable
data class SyncPushResponseDto(
    val table: String,
    val accepted: Int,
    val conflicts: List<SyncConflict> = emptyList()
)

@Serializable
data class SyncConflict(
    val id: String,
    val clientVersion: Long,
    val serverVersion: Long,
    val serverData: String
)

class SyncApi(private val apiClient: ApiClient) {

    private val client get() = apiClient.httpClient
    private val baseUrl get() = apiClient.getBaseUrl()

    suspend fun pullChanges(table: String, sinceVersion: Long): NetworkResult<SyncPullResponseDto> {
        return try {
            val response = client.get("$baseUrl/sync/pull") {
                parameter("table", table)
                parameter("since", sinceVersion)
            }
            val body = response.body<ApiResponse<SyncPullResponseDto>>()
            if (body.success && body.data != null) {
                NetworkResult.Success(body.data)
            } else {
                NetworkResult.Error(body.error ?: "Error pulling changes")
            }
        } catch (e: Exception) {
            NetworkResult.Error(e.message ?: "Network error during pull")
        }
    }

    suspend fun pushChanges(request: SyncPushRequest): NetworkResult<SyncPushResponseDto> {
        return try {
            val response = client.post("$baseUrl/sync/push") {
                setBody(request)
            }
            val body = response.body<ApiResponse<SyncPushResponseDto>>()
            if (body.success && body.data != null) {
                NetworkResult.Success(body.data)
            } else {
                NetworkResult.Error(body.error ?: "Error pushing changes")
            }
        } catch (e: Exception) {
            NetworkResult.Error(e.message ?: "Network error during push")
        }
    }
}
