package com.femexfut.network

import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.Serializable

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class RegisterRequest(val email: String, val password: String, val name: String, val tenantId: String? = null, val role: String = "VIEWER")

@Serializable
data class RefreshRequest(val refreshToken: String)

@Serializable
data class AuthResponseData(val accessToken: String, val refreshToken: String, val user: UserData)

@Serializable
data class UserData(val id: String, val email: String, val name: String, val role: String, val tenantId: String?, val avatarUrl: String?)

class AuthApi(private val client: ApiClient) {

    suspend fun login(email: String, password: String): NetworkResult<AuthResponseData> {
        return try {
            val response = client.httpClient.post("${client.getBaseUrl()}/auth/login") {
                setBody(LoginRequest(email, password))
            }
            val body = response.body<ApiResponse<AuthResponseData>>()
            if (body.success && body.data != null) {
                NetworkResult.Success(body.data)
            } else {
                NetworkResult.Error(body.error ?: "Login failed")
            }
        } catch (e: Exception) {
            NetworkResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun register(email: String, password: String, name: String, tenantId: String? = null): NetworkResult<AuthResponseData> {
        return try {
            val response = client.httpClient.post("${client.getBaseUrl()}/auth/register") {
                setBody(RegisterRequest(email, password, name, tenantId))
            }
            val body = response.body<ApiResponse<AuthResponseData>>()
            if (body.success && body.data != null) {
                NetworkResult.Success(body.data)
            } else {
                NetworkResult.Error(body.error ?: "Registration failed")
            }
        } catch (e: Exception) {
            NetworkResult.Error(e.message ?: "Network error")
        }
    }

    suspend fun refresh(refreshToken: String): NetworkResult<AuthResponseData> {
        return try {
            val response = client.httpClient.post("${client.getBaseUrl()}/auth/refresh") {
                setBody(RefreshRequest(refreshToken))
            }
            val body = response.body<ApiResponse<AuthResponseData>>()
            if (body.success && body.data != null) {
                NetworkResult.Success(body.data)
            } else {
                NetworkResult.Error(body.error ?: "Token refresh failed")
            }
        } catch (e: Exception) {
            NetworkResult.Error(e.message ?: "Network error")
        }
    }
}
