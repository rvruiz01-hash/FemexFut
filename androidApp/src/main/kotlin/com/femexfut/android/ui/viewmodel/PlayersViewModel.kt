package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.Team
import com.femexfut.domain.entities.Tournament
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class PlayersUiState(
    val players: List<Player> = emptyList(),
    val teams: List<Team> = emptyList(),
    val tournaments: List<Tournament> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedTeamId: String? = null,
    val selectedTournamentId: String? = null,
    val showCreateDialog: Boolean = false,
    val playerToEdit: Player? = null,
    val deleteTargetId: String? = null
) {
    /**
     * Lista filtrada client-side por (torneo → equipo). Esto evita tener
     * que recargar del backend cada vez que cambia un filtro: la lista
     * completa vive en `players` y acá derivamos lo que se ve en pantalla.
     *
     * Reglas:
     *  - Si hay equipo seleccionado: sólo jugadores de ese equipo
     *    (override al filtro de torneo).
     *  - Si hay torneo seleccionado: jugadores cuyo equipo pertenece a ese torneo.
     *  - Sin filtros: todos.
     */
    val visiblePlayers: List<Player>
        get() {
            if (selectedTeamId != null) {
                return players.filter { it.teamId == selectedTeamId }
            }
            if (selectedTournamentId != null) {
                val teamIdsInTournament = teams
                    .filter { it.tournamentId == selectedTournamentId }
                    .map { it.id }
                    .toSet()
                return players.filter { it.teamId in teamIdsInTournament }
            }
            return players
        }
}

class PlayersViewModel(
    private val playerRepository: PlayerRepository,
    private val teamRepository: TeamRepository,
    private val tournamentRepository: TournamentRepository,
    private val ownerL1Id: String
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
        loadTournaments()
        loadPlayers(teamId = null)
    }

    private fun loadTeams() {
        viewModelScope.launch {
            teamRepository.getTeams(ownerL1Id)
                .catch { /* errors already surface via the players flow */ }
                .collect { teams ->
                    _uiState.value = _uiState.value.copy(teams = teams)
                }
        }
    }

    private fun loadTournaments() {
        viewModelScope.launch {
            tournamentRepository.getTournaments(ownerL1Id)
                .catch { /* opcional, no bloquea la pantalla */ }
                .collect { tournaments ->
                    _uiState.value = _uiState.value.copy(tournaments = tournaments)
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
                playerRepository.getPlayersByOwnerL1(ownerL1Id)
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

    /**
     * Solo actualiza state. El filtro real se aplica via [PlayersUiState.visiblePlayers]
     * (client-side) — no necesitamos recargar el backend al cambiar de equipo.
     */
    fun filterByTeam(teamId: String?) {
        _uiState.value = _uiState.value.copy(selectedTeamId = teamId)
    }

    /**
     * Cambia el filtro de torneo. Si el equipo actualmente seleccionado no
     * pertenece al nuevo torneo, se limpia automáticamente para que la lista
     * se ajuste sin confundir al usuario. Filter es client-side.
     */
    fun filterByTournament(tournamentId: String?) {
        val currentTeamId = _uiState.value.selectedTeamId
        val teamStillValid = currentTeamId != null && _uiState.value.teams
            .firstOrNull { it.id == currentTeamId }
            ?.let { tournamentId == null || it.tournamentId == tournamentId } == true
        _uiState.value = _uiState.value.copy(
            selectedTournamentId = tournamentId,
            selectedTeamId = if (teamStillValid) currentTeamId else null
        )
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
