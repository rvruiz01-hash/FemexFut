package com.femexfut.network

import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class ManagedUserDto(
    val id: String,
    val name: String,
    val email: String,
    val role: String,
    val isActive: Boolean,
    val licenseNumber: String? = null,
    val parentUserId: String? = null,
    val createdAt: String,
    val createdBy: String? = null,
    val tournamentIds: List<String> = emptyList()
)

@Serializable
data class CreateUserDto(
    val name: String,
    val email: String,
    val password: String,
    val role: String,
    val licenseNumber: String? = null,
    val tournamentIds: List<String> = emptyList()
)

@Serializable
data class UpdateUserDto(
    val name: String,
    val email: String,
    val password: String? = null,
    val licenseNumber: String? = null
)

@Serializable
data class AssignVisorTournamentsDto(val tournamentIds: List<String>)

class UserApi(private val client: ApiClient) {

    suspend fun list(): NetworkResult<List<ManagedUserDto>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/admin/users")
        response.body<ApiResponse<List<ManagedUserDto>>>().toNetworkResult { it }
    }

    suspend fun create(dto: CreateUserDto): NetworkResult<ManagedUserDto> = safeCall {
        val response = client.httpClient.post("${client.getBaseUrl()}/admin/users") {
            setBody(dto)
        }
        response.body<ApiResponse<ManagedUserDto>>().toNetworkResult { it }
    }

    suspend fun update(id: String, dto: UpdateUserDto): NetworkResult<ManagedUserDto> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/admin/users/$id") {
            setBody(dto)
        }
        response.body<ApiResponse<ManagedUserDto>>().toNetworkResult { it }
    }

    suspend fun toggleActive(id: String): NetworkResult<ManagedUserDto> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/admin/users/$id/toggle-active")
        response.body<ApiResponse<ManagedUserDto>>().toNetworkResult { it }
    }

    suspend fun delete(id: String): NetworkResult<Unit> = safeCall {
        client.httpClient.delete("${client.getBaseUrl()}/admin/users/$id")
        NetworkResult.Success(Unit)
    }

    suspend fun setVisorTournaments(id: String, tournamentIds: List<String>): NetworkResult<ManagedUserDto> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/admin/users/$id/visor-tournaments") {
            setBody(AssignVisorTournamentsDto(tournamentIds))
        }
        response.body<ApiResponse<ManagedUserDto>>().toNetworkResult { it }
    }

    private inline fun <T> safeCall(block: () -> NetworkResult<T>): NetworkResult<T> = try {
        block()
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}

private inline fun <DTO, T> ApiResponse<DTO>.toNetworkResult(
    transform: (DTO) -> T
): NetworkResult<T> {
    return if (success && data != null) {
        NetworkResult.Success(transform(data))
    } else {
        NetworkResult.Error(error ?: "Request failed")
    }
}
