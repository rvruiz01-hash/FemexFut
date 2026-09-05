package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.Tournament
import com.femexfut.network.CreateUserDto
import com.femexfut.network.ManagedUserDto
import com.femexfut.network.NetworkResult
import com.femexfut.network.UpdateUserDto
import com.femexfut.network.UserApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class UsersUiState(
    val users: List<ManagedUserDto> = emptyList(),
    val tournaments: List<Tournament> = emptyList(),
    val roleFilter: String? = null, // null = all
    val isLoading: Boolean = false,
    val error: String? = null
) {
    val filteredUsers: List<ManagedUserDto>
        get() = if (roleFilter == null) users else users.filter { it.role == roleFilter }
}

class UsersViewModel(
    private val userApi: UserApi,
    private val tournamentRepository: TournamentRepository,
    private val ownerL1Id: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(UsersUiState(isLoading = true))
    val uiState: StateFlow<UsersUiState> = _uiState.asStateFlow()

    init {
        loadAll()
        loadTournaments()
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = userApi.list()) {
                is NetworkResult.Success -> _uiState.value = _uiState.value.copy(
                    users = result.data, isLoading = false
                )
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(
                    isLoading = false, error = result.message
                )
                is NetworkResult.Loading -> {}
            }
        }
    }

    private fun loadTournaments() {
        viewModelScope.launch {
            tournamentRepository.getTournaments(ownerL1Id)
                .catch { /* ignore */ }
                .collect { tournaments ->
                    _uiState.value = _uiState.value.copy(tournaments = tournaments)
                }
        }
    }

    fun setRoleFilter(role: String?) {
        _uiState.value = _uiState.value.copy(roleFilter = role)
    }

    fun create(
        name: String,
        email: String,
        password: String,
        role: String,
        licenseNumber: String? = null,
        tournamentIds: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            val dto = CreateUserDto(
                name = name,
                email = email,
                password = password,
                role = role,
                licenseNumber = licenseNumber?.takeIf { it.isNotBlank() },
                tournamentIds = tournamentIds
            )
            when (val result = userApi.create(dto)) {
                is NetworkResult.Success -> loadAll()
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(error = result.message)
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun update(
        id: String,
        name: String,
        email: String,
        password: String? = null,
        licenseNumber: String? = null
    ) {
        viewModelScope.launch {
            val dto = UpdateUserDto(
                name = name,
                email = email,
                password = password?.takeIf { it.isNotBlank() },
                licenseNumber = licenseNumber?.takeIf { it.isNotBlank() }
            )
            when (val result = userApi.update(id, dto)) {
                is NetworkResult.Success -> loadAll()
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(error = result.message)
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun toggleActive(id: String) {
        viewModelScope.launch {
            when (val result = userApi.toggleActive(id)) {
                is NetworkResult.Success -> loadAll()
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(error = result.message)
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            when (val result = userApi.delete(id)) {
                is NetworkResult.Success -> loadAll()
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(error = result.message)
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun setVisorTournaments(id: String, tournamentIds: List<String>) {
        viewModelScope.launch {
            when (val result = userApi.setVisorTournaments(id, tournamentIds)) {
                is NetworkResult.Success -> loadAll()
                is NetworkResult.Error -> _uiState.value = _uiState.value.copy(error = result.message)
                is NetworkResult.Loading -> {}
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
