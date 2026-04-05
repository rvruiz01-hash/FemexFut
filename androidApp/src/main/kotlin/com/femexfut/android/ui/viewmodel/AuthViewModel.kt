package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val tenantId: String? = null,
    val userId: String? = null,
    val userRole: String? = null,
    val userName: String? = null,
    val error: String? = null
)

class AuthViewModel(
    private val authApi: AuthApi,
    private val tokenProvider: TokenProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = authApi.login(email, password)) {
                is NetworkResult.Success -> {
                    val data = result.data
                    tokenProvider.saveTokens(data.accessToken, data.refreshToken)
                    _uiState.value = AuthUiState(
                        isAuthenticated = true,
                        tenantId = data.user.tenantId,
                        userId = data.user.id,
                        userRole = data.user.role,
                        userName = data.user.name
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
                    tokenProvider.saveTokens(data.accessToken, data.refreshToken)
                    _uiState.value = AuthUiState(
                        isAuthenticated = true,
                        tenantId = data.user.tenantId,
                        userId = data.user.id,
                        userRole = data.user.role,
                        userName = data.user.name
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
            _uiState.value = AuthUiState()
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
