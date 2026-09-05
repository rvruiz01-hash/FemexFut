package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.android.di.SessionStore
import com.femexfut.network.ApiClient
import com.femexfut.network.AuthApi
import com.femexfut.network.NetworkResult
import com.femexfut.network.TokenProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val ownerL1Id: String? = null,
    val userId: String? = null,
    val userRole: String? = null,
    val userName: String? = null,
    val userEmail: String? = null,
    val error: String? = null,
    // Impersonación: solo aplica cuando userRole == SUPER_ADMIN
    val impersonatedOrgId: String? = null,
    val impersonatedOrgName: String? = null
) {
    val isImpersonating: Boolean get() = impersonatedOrgId != null
    /**
     * Rol "efectivo" para la navegación. Si un SUPER_ADMIN está impersonando,
     * la app se comporta como ADMIN_L1; si no, conserva su rol real.
     */
    val effectiveRole: String? get() =
        if (userRole == "SUPER_ADMIN" && impersonatedOrgId != null) "ADMIN_L1" else userRole
    /**
     * ownerL1Id "efectivo": cuando el SUPER_ADMIN impersona, las pantallas que
     * piden ownerL1Id deben usar el id de la org impersonada.
     */
    val effectiveOwnerL1Id: String? get() = impersonatedOrgId ?: ownerL1Id
}

class AuthViewModel(
    private val authApi: AuthApi,
    private val tokenProvider: TokenProvider,
    private val apiClient: ApiClient,
    private val sessionStore: SessionStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        // Restaurar sesión persistida si existe. Esto evita que el usuario tenga
        // que loguearse de nuevo cada vez que abre la app desde cero.
        // Los tokens los lee TokenProvider (también desde SessionStore).
        if (sessionStore.hasPersistedSession) {
            val impOrgId = sessionStore.impersonatedOrgId
            val impOrgName = sessionStore.impersonatedOrgName

            // Re-aplicar impersonación al ApiClient si quedó guardada (super admin
            // que cerró la app mientras "veía como" una org).
            if (impOrgId != null) {
                apiClient.setImpersonation(impOrgId)
            } else {
                apiClient.clearImpersonation()
            }
            // Reset cache del plugin Auth por si quedó algo de un proceso
            // anterior (no debería, pero es defensivo).
            apiClient.invalidateAuthTokens()

            _uiState.value = AuthUiState(
                isAuthenticated = true,
                userId = sessionStore.userId,
                userName = sessionStore.userName,
                userEmail = sessionStore.userEmail,
                userRole = sessionStore.userRole,
                ownerL1Id = sessionStore.ownerL1Id,
                impersonatedOrgId = impOrgId,
                impersonatedOrgName = impOrgName
            )
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = authApi.login(email, password)) {
                is NetworkResult.Success -> {
                    val data = result.data
                    // Persistir TODO en SessionStore: tokens + user info.
                    // saveSession también limpia impersonación previa por si quedaba.
                    sessionStore.saveSession(
                        accessToken = data.accessToken,
                        refreshToken = data.refreshToken,
                        userId = data.user.id,
                        userEmail = data.user.email,
                        userName = data.user.name,
                        userRole = data.user.role,
                        ownerL1Id = data.user.ownerL1Id
                    )
                    apiClient.clearImpersonation()
                    // Forzar al plugin Auth a re-leer tokens del provider en el
                    // próximo request — si no, sigue mandando el access token
                    // viejo (o null) cacheado en memoria.
                    apiClient.invalidateAuthTokens()
                    _uiState.value = AuthUiState(
                        isAuthenticated = true,
                        ownerL1Id = data.user.ownerL1Id,
                        userId = data.user.id,
                        userRole = data.user.role,
                        userName = data.user.name,
                        userEmail = data.user.email
                    )
                }
                is NetworkResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = result.message
                    )
                }
                is NetworkResult.Loading -> { /* no-op */ }
            }
        }
    }

    fun register(email: String, password: String, name: String, tenantSlug: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = authApi.register(email, password, name, tenantSlug)) {
                is NetworkResult.Success -> {
                    val data = result.data
                    sessionStore.saveSession(
                        accessToken = data.accessToken,
                        refreshToken = data.refreshToken,
                        userId = data.user.id,
                        userEmail = data.user.email,
                        userName = data.user.name,
                        userRole = data.user.role,
                        ownerL1Id = data.user.ownerL1Id
                    )
                    apiClient.clearImpersonation()
                    // Forzar al plugin Auth a re-leer tokens del provider en el
                    // próximo request — si no, sigue mandando el access token
                    // viejo (o null) cacheado en memoria.
                    apiClient.invalidateAuthTokens()
                    _uiState.value = AuthUiState(
                        isAuthenticated = true,
                        ownerL1Id = data.user.ownerL1Id,
                        userId = data.user.id,
                        userRole = data.user.role,
                        userName = data.user.name,
                        userEmail = data.user.email
                    )
                }
                is NetworkResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = result.message
                    )
                }
                is NetworkResult.Loading -> { /* no-op */ }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            tokenProvider.clearTokens()
            apiClient.clearImpersonation()
            apiClient.invalidateAuthTokens()
            // Borra TODO el SessionStore (tokens + user + impersonación).
            sessionStore.clearAll()
            _uiState.value = AuthUiState()
        }
    }

    /**
     * Llamar después de restaurar sesión persistida y/o cuando una pantalla
     * detecta un 401 que el plugin Auth no pudo recuperar (refresh failed).
     * Limpia tokens + estado para forzar al usuario a re-login.
     */
    fun forceLoggedOut() {
        viewModelScope.launch {
            tokenProvider.clearTokens()
            apiClient.clearImpersonation()
            apiClient.invalidateAuthTokens()
            sessionStore.clearAll()
            _uiState.value = AuthUiState()
        }
    }

    /** SUPER_ADMIN entra a "ver como" una organización L1. */
    fun startImpersonation(orgId: String, orgName: String) {
        if (_uiState.value.userRole != "SUPER_ADMIN") return
        apiClient.setImpersonation(orgId)
        sessionStore.saveImpersonation(orgId, orgName)
        _uiState.value = _uiState.value.copy(
            impersonatedOrgId = orgId,
            impersonatedOrgName = orgName
        )
    }

    /** Vuelve al modo SUPER_ADMIN normal. */
    fun stopImpersonation() {
        apiClient.clearImpersonation()
        sessionStore.clearImpersonation()
        _uiState.value = _uiState.value.copy(
            impersonatedOrgId = null,
            impersonatedOrgName = null
        )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
