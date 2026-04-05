package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlayersUiState(
    val players: List<Player> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedTeamId: String? = null,
    val showCreateDialog: Boolean = false
)

class PlayersViewModel(
    private val playerRepository: PlayerRepository,
    private val tenantId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayersUiState(isLoading = true))
    val uiState: StateFlow<PlayersUiState> = _uiState.asStateFlow()

    init {
        loadPlayers()
    }

    private fun loadPlayers() {
        viewModelScope.launch {
            playerRepository.getPlayersByTenant(tenantId).collect { players ->
                _uiState.value = _uiState.value.copy(
                    players = players,
                    isLoading = false
                )
            }
        }
    }

    fun filterByTeam(teamId: String?) {
        _uiState.value = _uiState.value.copy(selectedTeamId = teamId, isLoading = true)
        viewModelScope.launch {
            val flow = if (teamId != null) {
                playerRepository.getPlayersByTeam(teamId)
            } else {
                playerRepository.getPlayersByTenant(tenantId)
            }
            flow.collect { players ->
                _uiState.value = _uiState.value.copy(
                    players = players,
                    isLoading = false
                )
            }
        }
    }

    fun createPlayer(
        name: String,
        teamId: String,
        position: PlayerPosition,
        jerseyNumber: Int?,
        curp: String?
    ) {
        viewModelScope.launch {
            try {
                val player = Player(
                    id = generateId(),
                    tenantId = tenantId,
                    teamId = teamId,
                    name = name,
                    jerseyNumber = jerseyNumber,
                    position = position,
                    curp = curp,
                    syncStatus = SyncStatus.PENDING
                )
                playerRepository.insertPlayer(player)
                _uiState.value = _uiState.value.copy(showCreateDialog = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun deletePlayer(id: String) {
        viewModelScope.launch {
            try {
                playerRepository.deletePlayer(id)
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
