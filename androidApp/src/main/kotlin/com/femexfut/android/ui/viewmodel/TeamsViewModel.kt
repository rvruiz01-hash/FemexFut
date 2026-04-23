package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TeamRepository
import com.femexfut.domain.entities.Team
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class TeamsUiState(
    val teams: List<Team> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showCreateDialog: Boolean = false,
    val teamToEdit: Team? = null,
    val deleteTargetId: String? = null
)

class TeamsViewModel(
    private val teamRepository: TeamRepository,
    private val tenantId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(TeamsUiState(isLoading = true))
    val uiState: StateFlow<TeamsUiState> = _uiState.asStateFlow()

    init {
        loadTeams()
    }

    private fun loadTeams() {
        viewModelScope.launch {
            teamRepository.getTeams(tenantId)
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Error al cargar equipos"
                    )
                }
                .collect { teams ->
                    _uiState.value = _uiState.value.copy(
                        teams = teams,
                        isLoading = false,
                        error = null
                    )
                }
        }
    }

    fun createTeam(name: String, shortName: String?, colors: String) {
        viewModelScope.launch {
            try {
                teamRepository.createTeam(
                    name = name,
                    shortName = shortName,
                    colors = colors
                )
                _uiState.value = _uiState.value.copy(showCreateDialog = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun updateTeam(team: Team) {
        viewModelScope.launch {
            try {
                teamRepository.updateTeam(team)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun deleteTeam(id: String) {
        viewModelScope.launch {
            try {
                teamRepository.deleteTeam(id)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun submitEdit(name: String, shortName: String?) {
        val team = _uiState.value.teamToEdit ?: return
        viewModelScope.launch {
            try {
                teamRepository.updateTeam(team.copy(name = name, shortName = shortName))
                _uiState.value = _uiState.value.copy(teamToEdit = null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun showEditDialog(team: Team) {
        _uiState.value = _uiState.value.copy(teamToEdit = team)
    }

    fun closeEditDialog() {
        _uiState.value = _uiState.value.copy(teamToEdit = null)
    }

    fun showDeleteConfirm(id: String) {
        _uiState.value = _uiState.value.copy(deleteTargetId = id)
    }

    fun closeDeleteConfirm() {
        _uiState.value = _uiState.value.copy(deleteTargetId = null)
    }

    fun confirmDelete() {
        val id = _uiState.value.deleteTargetId ?: return
        _uiState.value = _uiState.value.copy(deleteTargetId = null)
        deleteTeam(id)
    }

    fun toggleCreateDialog() {
        _uiState.value = _uiState.value.copy(
            showCreateDialog = !_uiState.value.showCreateDialog
        )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
