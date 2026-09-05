package com.femexfut.network

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.auth.*
import io.ktor.client.plugins.auth.providers.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json

class ApiClient(
    private val baseUrl: String = "http://10.0.2.2:8080/api/v1",
    private val tokenProvider: TokenProvider
) {
    /**
     * Cuando el SUPER_ADMIN está "viendo como" un L1, este id se inyecta como
     * header X-Impersonate-L1 en cada request. El backend lo honra solo si el
     * JWT pertenece a SUPER_ADMIN, así que es seguro mandarlo siempre.
     */
    var impersonateL1Id: String? = null

    fun setImpersonation(l1Id: String) {
        impersonateL1Id = l1Id
    }

    fun clearImpersonation() {
        impersonateL1Id = null
    }

    /**
     * Invalida el cache interno del plugin Auth. Hay que llamarlo después de
     * un login/logout exitoso porque el plugin cachea las BearerTokens en
     * memoria a partir del PRIMER request — si los tokens cambian fuera de
     * banda (por login nuevo), el plugin sigue mandando los viejos hasta el
     * próximo 401. Esto es la causa del bug "token is not valid" después de
     * relogin.
     */
    fun invalidateAuthTokens() {
        try {
            httpClient.authProvider<BearerAuthProvider>()?.clearToken()
        } catch (_: Throwable) { /* plugin no instalado / sin tokens */ }
    }

    val httpClient = HttpClient {
        install(ContentNegotiation) {
            json(Json {
                prettyPrint = true
                isLenient = true
                ignoreUnknownKeys = true
                encodeDefaults = true
            })
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 10_000
        }
        // Auth Bearer plugin: inyecta Authorization: Bearer <access> y, si recibe
        // 401, llama a refreshTokens() UNA vez automáticamente. Si el refresh
        // funciona, reintenta el request original con el nuevo access token.
        // Si falla, propaga el 401 al caller (que disparará logout).
        install(Auth) {
            bearer {
                loadTokens {
                    val access = tokenProvider.getAccessToken()
                    val refresh = tokenProvider.getRefreshToken()
                    if (!access.isNullOrBlank()) {
                        BearerTokens(access, refresh ?: "")
                    } else null
                }
                refreshTokens {
                    val refresh = tokenProvider.getRefreshToken()
                    if (refresh.isNullOrBlank()) {
                        tokenProvider.clearTokens()
                        return@refreshTokens null
                    }
                    try {
                        // markAsRefreshTokenRequest() evita recursión infinita:
                        // este sub-request NO pasa por el interceptor de Auth.
                        val response = client.post("$baseUrl/auth/refresh") {
                            markAsRefreshTokenRequest()
                            contentType(ContentType.Application.Json)
                            setBody(RefreshRequest(refresh))
                        }
                        if (!response.status.isSuccess()) {
                            tokenProvider.clearTokens()
                            return@refreshTokens null
                        }
                        val body = response.body<ApiResponse<AuthResponseData>>()
                        val data = body.data
                        if (!body.success || data == null) {
                            tokenProvider.clearTokens()
                            return@refreshTokens null
                        }
                        tokenProvider.saveTokens(data.accessToken, data.refreshToken)
                        BearerTokens(data.accessToken, data.refreshToken)
                    } catch (_: Throwable) {
                        tokenProvider.clearTokens()
                        null
                    }
                }
                sendWithoutRequest { request ->
                    val path = request.url.encodedPath
                    !path.endsWith("/auth/login") &&
                        !path.endsWith("/auth/refresh") &&
                        !path.endsWith("/auth/register")
                }
            }
        }
        defaultRequest {
            contentType(ContentType.Application.Json)
            // El header Authorization lo inyecta el plugin Auth (Bearer). No lo
            // duplicamos acá. Sólo agregamos el header de impersonación.
            impersonateL1Id?.let { header("X-Impersonate-L1", it) }
        }
    }

    fun getBaseUrl() = baseUrl
}

interface TokenProvider {
    fun getAccessToken(): String?
    fun getRefreshToken(): String?
    suspend fun saveTokens(accessToken: String, refreshToken: String)
    suspend fun clearTokens()
}
