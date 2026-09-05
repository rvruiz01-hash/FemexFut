package com.femexfut.network

import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.Serializable

/**
 * Endpoints "/me" — operaciones del usuario logueado sobre su propia cuenta.
 *
 * Hoy: PUT /me/password
 *   Cambia la propia contraseña validando la actual. Cualquier rol logueado
 *   puede usarlo (DT, ARBITRO, VISOR, L2, L1, SUPER_ADMIN).
 */
@Serializable
data class ChangePasswordRequestDto(
    val currentPassword: String,
    val newPassword: String
)

class MeApi(private val client: ApiClient) {

    suspend fun changePassword(currentPassword: String, newPassword: String): NetworkResult<Unit> = try {
        val response = client.httpClient.put("${client.getBaseUrl()}/me/password") {
            setBody(ChangePasswordRequestDto(currentPassword, newPassword))
        }
        if (response.status.isSuccess()) {
            NetworkResult.Success(Unit)
        } else {
            // Algunos backends devuelven body con shape ApiResponse{ success, error };
            // otros sólo el status. Intentamos parsear el body para tomar el mensaje.
            val msg = runCatching { response.body<ApiResponse<Unit>>().error }.getOrNull()
                ?: "No se pudo cambiar la contraseña (HTTP ${response.status.value})"
            NetworkResult.Error(msg)
        }
    } catch (e: Exception) {
        NetworkResult.Error(e.message ?: "Network error")
    }
}
