package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.Team
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class PlayersUiState(
    val players: List<Player> = emptyList(),
    val teams: List<Team> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedTeamId: String? = null,
    val showCreateDialog: Boolean = false,
    val playerToEdit: Player? = null,
    val deleteTargetId: String? = null
)

class PlayersViewModel(
    private val playerRepository: PlayerRepository,
    private val teamRepository: TeamRepository,
    private val tenantId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayersUiState(isLoading = true))
    val uiState: StateFlow<PlayersUiState> = _uiState.asStateFlow()

    /**
     * Holds the current player-loading job so [filterByTeam] can cancel the
     * previous flow before starting a new one (otherwise both keep emitting
     * and the UI flickers between filtered and unfiltered lists).
     */
    private var playersJob: Job? = null

    init {
        loadTeams()
        loadPlayers(teamId = null)
    }

    private fun loadTeams() {
        viewModelScope.launch {
            teamRepository.getTeams(tenantId)
                .catch { /* errors already surface via the players flow */ }
                .collect { teams ->
                    _uiState.value = _uiState.value.copy(teams = teams)
                }
        }
    }

    private fun loadPlayers(teamId: String?) {
        playersJob?.cancel()
        _uiState.value = _uiState.value.copy(isLoading = true)
        playersJob = viewModelScope.launch {
            val flow = if (teamId != null) {
                playerRepository.getPlayersByTeam(teamId)
            } else {
                playerRepository.getPlayersByTenant(tenantId)
            }
            flow
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Error al cargar jugadores"
                    )
                }
                .collect { players ->
                    _uiState.value = _uiState.value.copy(
                        players = players,
                        isLoading = false,
                        error = null
                    )
                }
        }
    }

    fun filterByTeam(teamId: String?) {
        _uiState.value = _uiState.value.copy(selectedTeamId = teamId)
        loadPlayers(teamId)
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
                playerRepository.createPlayer(
                    teamId = teamId,
                    name = name,
                    position = position,
                    jerseyNumber = jerseyNumber,
                    curp = curp
                )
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

    fun updatePlayer(name: String, position: PlayerPosition, jerseyNumber: Int?, curp: String?) {
        val player = _uiState.value.playerToEdit ?: return
        viewModelScope.launch {
            try {
                playerRepository.updatePlayer(
                    player.copy(name = name, position = position, jerseyNumber = jerseyNumber, curp = curp)
                )
                _uiState.value = _uiState.value.copy(playerToEdit = null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun showEditDialog(player: Player) {
        _uiState.value = _uiState.value.copy(playerToEdit = player)
    }

    fun closeEditDialog() {
        _uiState.value = _uiState.value.copy(playerToEdit = null)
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
        deletePlayer(id)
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
