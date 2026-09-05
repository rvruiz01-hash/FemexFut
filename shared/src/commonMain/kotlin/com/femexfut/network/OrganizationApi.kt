package com.femexfut.network

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.Serializable

@Serializable
data class OrganizationDto(
    val id: String,
    val adminName: String,
    val email: String,
    val organizationName: String,
    val organizationSlug: String,
    val organizationLogoUrl: String? = null,
    val isActive: Boolean,
    val createdAt: String,
    val createdBy: String? = null
)

@Serializable
data class CreateOrganizationDto(
    val adminName: String,
    val email: String,
    val password: String,
    val organizationName: String,
    val organizationSlug: String,
    val organizationLogoUrl: String? = null,
    val acceptAutoSlug: Boolean = false
)

@Serializable
data class SlugCheckDto(val available: Boolean, val suggestion: String)

@Serializable
private data class SuggestionPayload(val suggestion: String? = null)

/**
 * Result for the create() call. Adds a typed SlugConflict variant so the UI
 * can show the suggestion banner like the web admin does.
 */
sealed class CreateOrgResult {
    data class Success(val org: OrganizationDto) : CreateOrgResult()
    data class SlugConflict(val suggestion: String) : CreateOrgResult()
    data class Error(val message: String) : CreateOrgResult()
}

class OrganizationApi(private val client: ApiClient) {

    suspend fun list(): NetworkResult<List<OrganizationDto>> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/admin/organizations")
        response.body<ApiResponse<List<OrganizationDto>>>().toNetworkResult { it }
    }

    suspend fun checkSlug(slug: String): NetworkResult<SlugCheckDto> = safeCall {
        val response = client.httpClient.get("${client.getBaseUrl()}/admin/organizations/check-slug") {
            parameter("slug", slug)
        }
        response.body<ApiResponse<SlugCheckDto>>().toNetworkResult { it }
    }

    suspend fun create(dto: CreateOrganizationDto): CreateOrgResult {
        return try {
            val response = client.httpClient.post("${client.getBaseUrl()}/admin/organizations") {
                setBody(dto)
            }
            if (response.status == HttpStatusCode.Conflict) {
                val body = response.body<ApiResponse<SuggestionPayload>>()
                val suggestion = body.data?.suggestion ?: ""
                CreateOrgResult.SlugConflict(suggestion)
            } else {
                val body = response.body<ApiResponse<OrganizationDto>>()
                if (body.success && body.data != null) CreateOrgResult.Success(body.data)
                else CreateOrgResult.Error(body.error ?: "No se pudo crear la organización")
            }
        } catch (e: Exception) {
            CreateOrgResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun toggleActive(id: String): NetworkResult<OrganizationDto> = safeCall {
        val response = client.httpClient.put("${client.getBaseUrl()}/admin/organizations/$id/toggle-active")
        response.body<ApiResponse<OrganizationDto>>().toNetworkResult { it }
    }

    suspend fun delete(id: String): NetworkResult<Unit> = safeCall {
        client.httpClient.delete("${client.getBaseUrl()}/admin/organizations/$id")
        NetworkResult.Success(Unit)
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
