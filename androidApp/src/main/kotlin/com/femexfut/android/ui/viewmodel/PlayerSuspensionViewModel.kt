package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.PlayerSuspensionRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerSuspension
import com.femexfut.domain.entities.Team
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class PlayerSuspensionUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val suspensions: List<PlayerSuspension> = emptyList(),
    val teams: List<Team> = emptyList(),
    val players: List<Player> = emptyList(),
    val activeOnly: Boolean = false,
    val teamFilter: String? = null,
    val saving: Boolean = false,
    val formError: String? = null
)

class PlayerSuspensionViewModel(
    private val repo: PlayerSuspensionRepository,
    private val teamRepository: TeamRepository,
    private val playerRepository: PlayerRepository,
    private val ownerL1Id: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerSuspensionUiState())
    val uiState: StateFlow<PlayerSuspensionUiState> = _uiState.asStateFlow()

    init {
        loadStatic()
        reload()
    }

    private fun loadStatic() {
        viewModelScope.launch {
            try {
                val teams = teamRepository.getTeams(ownerL1Id).first()
                val players = playerRepository.getPlayersByOwnerL1(ownerL1Id).first()
                _uiState.value = _uiState.value.copy(teams = teams, players = players)
            } catch (_: Exception) { /* keep going */ }
        }
    }

    fun setActiveOnly(value: Boolean) {
        _uiState.value = _uiState.value.copy(activeOnly = value)
        reload()
    }

    fun setTeamFilter(teamId: String?) {
        _uiState.value = _uiState.value.copy(teamFilter = teamId)
        reload()
    }

    fun reload() {
        val s = _uiState.value
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val list = repo.list(activeOnly = if (s.activeOnly) true else null, teamId = s.teamFilter)
                _uiState.value = _uiState.value.copy(isLoading = false, suspensions = list)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = e.message)
            }
        }
    }

    fun create(playerId: String, reason: String, startsAt: String, endsAt: String?, matchesCount: Int?, onDone: () -> Unit) {
        if (reason.isBlank()) { _uiState.value = _uiState.value.copy(formError = "Indicá la razón"); return }
        if (endsAt == null && matchesCount == null) {
            _uiState.value = _uiState.value.copy(formError = "Indicá fecha de fin o cantidad de partidos"); return
        }
        _uiState.value = _uiState.value.copy(saving = true, formError = null)
        viewModelScope.launch {
            try {
                repo.create(playerId, reason, startsAt, endsAt, matchesCount)
                _uiState.value = _uiState.value.copy(saving = false)
                reload()
                onDone()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(saving = false, formError = e.message ?: "Error al crear")
            }
        }
    }

    fun cancel(id: String) {
        viewModelScope.launch {
            try {
                repo.cancel(id)
                reload()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun clearFormError() { _uiState.value = _uiState.value.copy(formError = null) }
}
