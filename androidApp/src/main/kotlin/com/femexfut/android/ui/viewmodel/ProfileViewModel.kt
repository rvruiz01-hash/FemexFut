package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.network.MeApi
import com.femexfut.network.NetworkResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProfileUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val success: Boolean = false
)

/**
 * VM de la pantalla "Mi perfil". Por ahora sólo expone cambio de contraseña.
 * Los datos del user (name, email, role) se leen directo del AuthViewModel desde
 * la screen — no los duplicamos acá.
 */
class ProfileViewModel(private val meApi: MeApi) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    fun changePassword(currentPassword: String, newPassword: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null, success = false)
            when (val result = meApi.changePassword(currentPassword, newPassword)) {
                is NetworkResult.Success ->
                    _uiState.value = _uiState.value.copy(isLoading = false, success = true)
                is NetworkResult.Error ->
                    _uiState.value = _uiState.value.copy(isLoading = false, error = result.message)
                is NetworkResult.Loading -> { /* no-op */ }
            }
        }
    }

    fun clearFlags() {
        _uiState.value = ProfileUiState()
    }
}
