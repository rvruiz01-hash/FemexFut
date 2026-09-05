package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TeamRepository
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.Team
import com.femexfut.domain.entities.Tournament
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class TeamsUiState(
    val teams: List<Team> = emptyList(),
    val tournaments: List<Tournament> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showCreateDialog: Boolean = false,
    val teamToEdit: Team? = null,
    val deleteTargetId: String? = null,
    // Replicate flow: el equipo origen se setea al abrir el dialog;
    // replicateError muestra mensaje del backend (ej: torneo igual al origen).
    val replicateTarget: Team? = null,
    val replicateError: String? = null,
    val replicating: Boolean = false,
    // Filtro client-side por torneo. null = "Todos".
    val selectedTournamentId: String? = null
) {
    /** Lista mostrada en la UI: aplica filtro por torneo si está activo. */
    val visibleTeams: List<Team>
        get() = if (selectedTournamentId == null) teams
                else teams.filter { it.tournamentId == selectedTournamentId }
}

class TeamsViewModel(
    private val teamRepository: TeamRepository,
    private val tournamentRepository: TournamentRepository,
    private val ownerL1Id: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(TeamsUiState(isLoading = true))
    val uiState: StateFlow<TeamsUiState> = _uiState.asStateFlow()

    init {
        loadTeams()
        loadTournaments()
    }

    private fun loadTeams() {
        viewModelScope.launch {
            teamRepository.getTeams(ownerL1Id)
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

    private fun loadTournaments() {
        viewModelScope.launch {
            tournamentRepository.getTournaments(ownerL1Id)
                .catch { /* ignorar; el listado de equipos sigue funcionando */ }
                .collect { tournaments ->
                    _uiState.value = _uiState.value.copy(tournaments = tournaments)
                }
        }
    }

    fun createTeam(name: String, tournamentId: String, shortName: String?, colors: String, dtUserId: String? = null) {
        viewModelScope.launch {
            try {
                teamRepository.createTeam(
                    name = name,
                    tournamentId = tournamentId,
                    shortName = shortName,
                    colors = colors,
                    dtUserId = dtUserId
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

    fun openReplicate(team: Team) {
        _uiState.value = _uiState.value.copy(
            replicateTarget = team,
            replicateError = null
        )
    }

    fun closeReplicate() {
        _uiState.value = _uiState.value.copy(
            replicateTarget = null,
            replicateError = null,
            replicating = false
        )
    }

    fun replicateTeam(targetTournamentId: String) {
        val source = _uiState.value.replicateTarget ?: return
        if (targetTournamentId == source.tournamentId) {
            _uiState.value = _uiState.value.copy(
                replicateError = "El torneo destino debe ser distinto al origen"
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(replicating = true, replicateError = null)
            try {
                teamRepository.replicateTeam(source.id, targetTournamentId)
                _uiState.value = _uiState.value.copy(
                    replicateTarget = null,
                    replicating = false,
                    replicateError = null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    replicating = false,
                    replicateError = e.message ?: "Error al replicar"
                )
            }
        }
    }

    fun filterByTournament(tournamentId: String?) {
        _uiState.value = _uiState.value.copy(selectedTournamentId = tournamentId)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
