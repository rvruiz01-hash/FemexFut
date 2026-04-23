package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.MatchRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchEvent
import com.femexfut.domain.entities.Team
import com.femexfut.domain.entities.Tournament
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class MatchesUiState(
    val matches: List<Match> = emptyList(),
    val tournaments: List<Tournament> = emptyList(),
    val teams: List<Team> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val showCreateDialog: Boolean = false,
    val selectedTournamentId: String? = null,
    val matchToEdit: Match? = null,
    val deleteTargetId: String? = null
)

class MatchesViewModel(
    private val matchRepository: MatchRepository,
    private val tournamentRepository: TournamentRepository,
    private val teamRepository: TeamRepository,
    private val tenantId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(MatchesUiState(isLoading = true))
    val uiState: StateFlow<MatchesUiState> = _uiState.asStateFlow()

    init {
        loadMatches()
        loadTournamentsAndTeams()
    }

    private fun loadMatches() {
        viewModelScope.launch {
            matchRepository.getMatches(
                tenantId = tenantId,
                tournamentId = _uiState.value.selectedTournamentId
            )
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Error al cargar partidos"
                    )
                }
                .collect { matches ->
                    _uiState.value = _uiState.value.copy(
                        matches = matches,
                        isLoading = false,
                        isRefreshing = false,
                        error = null
                    )
                }
        }
    }

    private fun loadTournamentsAndTeams() {
        viewModelScope.launch {
            tournamentRepository.getTournaments(tenantId)
                .catch { /* silently ignore — dialog will just show empty list */ }
                .collect { tournaments ->
                    _uiState.value = _uiState.value.copy(tournaments = tournaments)
                }
        }
        viewModelScope.launch {
            teamRepository.getTeams(tenantId)
                .catch { /* silently ignore */ }
                .collect { teams ->
                    _uiState.value = _uiState.value.copy(teams = teams)
                }
        }
    }

    fun filterByTournament(tournamentId: String?) {
        _uiState.value = _uiState.value.copy(
            selectedTournamentId = tournamentId,
            isLoading = true
        )
        loadMatches()
    }

    fun createMatch(
        tournamentId: String,
        homeTeamId: String,
        awayTeamId: String,
        matchDate: String,
        matchday: Int?
    ) {
        viewModelScope.launch {
            try {
                matchRepository.createMatch(
                    tournamentId = tournamentId,
                    homeTeamId = homeTeamId,
                    awayTeamId = awayTeamId,
                    matchDate = matchDate,
                    matchday = matchday
                )
                _uiState.value = _uiState.value.copy(showCreateDialog = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun refresh() {
        _uiState.value = _uiState.value.copy(isRefreshing = true)
        matchRepository.refresh()
        // isRefreshing se resetea cuando llegan los nuevos datos en loadMatches()
    }

    fun toggleCreateDialog() {
        _uiState.value = _uiState.value.copy(
            showCreateDialog = !_uiState.value.showCreateDialog
        )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun showEditDialog(match: Match) {
        _uiState.value = _uiState.value.copy(matchToEdit = match)
    }

    fun closeEditDialog() {
        _uiState.value = _uiState.value.copy(matchToEdit = null)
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
        viewModelScope.launch {
            try {
                matchRepository.deleteMatch(id)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun submitEdit(matchDate: String, matchday: Int?, status: String, homeScore: Int, awayScore: Int) {
        val match = _uiState.value.matchToEdit ?: return
        viewModelScope.launch {
            try {
                matchRepository.updateMatch(
                    match.copy(
                        matchDate = matchDate,
                        matchday = matchday,
                        status = com.femexfut.domain.entities.MatchStatus.valueOf(status),
                        homeScore = homeScore,
                        awayScore = awayScore
                    )
                )
                _uiState.value = _uiState.value.copy(matchToEdit = null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }
}
