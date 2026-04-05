package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TeamRepository
import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Team
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock

data class TeamsUiState(
    val teams: List<Team> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showCreateDialog: Boolean = false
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
            teamRepository.getTeams(tenantId).collect { teams ->
                _uiState.value = _uiState.value.copy(
                    teams = teams,
                    isLoading = false
                )
            }
        }
    }

    fun createTeam(name: String, shortName: String?, colors: String) {
        viewModelScope.launch {
            try {
                val team = Team(
                    id = generateId(),
                    tenantId = tenantId,
                    name = name,
                    shortName = shortName,
                    colors = colors,
                    syncStatus = SyncStatus.PENDING
                )
                teamRepository.insertTeam(team)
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

    fun toggleCreateDialog() {
        _uiState.value = _uiState.value.copy(
            showCreateDialog = !_uiState.value.showCreateDialog
        )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    private fun generateId(): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return (1..24).map { chars.random() }.joinToString("")
    }
}
