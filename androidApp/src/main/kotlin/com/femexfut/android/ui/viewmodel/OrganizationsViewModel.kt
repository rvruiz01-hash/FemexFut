package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.network.CreateOrgResult
import com.femexfut.network.CreateOrganizationDto
import com.femexfut.network.NetworkResult
import com.femexfut.network.OrganizationApi
import com.femexfut.network.OrganizationDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class OrganizationsUiState(
    val organizations: List<OrganizationDto> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    /** Si el último create devolvió 409, acá guardamos la sugerencia. */
    val slugSuggestion: String? = null,
    val isSubmitting: Boolean = false
)

class OrganizationsViewModel(
    private val organizationApi: OrganizationApi
) : ViewModel() {

    private val _uiState = MutableStateFlow(OrganizationsUiState(isLoading = true))
    val uiState: StateFlow<OrganizationsUiState> = _uiState.asStateFlow()

    init {
        loadAll()
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = organizationApi.list()) {
                is NetworkResult.Success -> _uiState.value = _uiState.value.copy(
                    organizations = result.data, isLoading = false
                )
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(
                    isLoading = false, error = result.message
                )
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun create(
        adminName: String,
        email: String,
        password: String,
        organizationName: String,
        organizationSlug: String,
        organizationLogoUrl: String? = null,
        acceptAutoSlug: Boolean = false,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSubmitting = true, error = null)
            val dto = CreateOrganizationDto(
                adminName = adminName,
                email = email,
                password = password,
                organizationName = organizationName,
                organizationSlug = organizationSlug,
                organizationLogoUrl = organizationLogoUrl?.takeIf { it.isNotBlank() },
                acceptAutoSlug = acceptAutoSlug
            )
            when (val r = organizationApi.create(dto)) {
                is CreateOrgResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isSubmitting = false,
                        slugSuggestion = null
                    )
                    onSuccess()
                    loadAll()
                }
                is CreateOrgResult.SlugConflict -> {
                    _uiState.value = _uiState.value.copy(
                        isSubmitting = false,
                        slugSuggestion = r.suggestion
                    )
                }
                is CreateOrgResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isSubmitting = false,
                        error = r.message
                    )
                }
            }
        }
    }

    fun toggleActive(id: String) {
        viewModelScope.launch {
            when (val r = organizationApi.toggleActive(id)) {
                is NetworkResult.Success -> loadAll()
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(error = r.message)
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            when (val r = organizationApi.delete(id)) {
                is NetworkResult.Success -> loadAll()
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(error = r.message)
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun clearSlugSuggestion() {
        _uiState.value = _uiState.value.copy(slugSuggestion = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
