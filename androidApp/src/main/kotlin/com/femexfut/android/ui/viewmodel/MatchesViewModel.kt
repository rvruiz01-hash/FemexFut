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
    val matchToEdit: Match? = null,
    val deleteTargetId: String? = null,
    // Filtros client-side de la pantalla. null = "Todos".
    val filterTournamentId: String? = null,
    val filterMatchday: Int? = null,
    val filterStatus: String? = null
) {
    /** Lista filtrada client-side por torneo + jornada + estado. */
    val visibleMatches: List<Match>
        get() = matches.filter {
            (filterTournamentId == null || it.tournamentId == filterTournamentId) &&
            (filterMatchday == null || it.matchday == filterMatchday) &&
            (filterStatus == null || it.status.name == filterStatus)
        }

    /** Jornadas únicas (solo del torneo filtrado, si hay) — para el dropdown. */
    val availableMatchdays: List<Int>
        get() = matches
            .filter { filterTournamentId == null || it.tournamentId == filterTournamentId }
            .mapNotNull { it.matchday }
            .distinct()
            .sorted()
}

class MatchesViewModel(
    private val matchRepository: MatchRepository,
    private val tournamentRepository: TournamentRepository,
    private val teamRepository: TeamRepository,
    private val ownerL1Id: String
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
                ownerL1Id = ownerL1Id,
                tournamentId = null  // siempre traemos todos; filtros son client-side via visibleMatches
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
            tournamentRepository.getTournaments(ownerL1Id)
                .catch { /* silently ignore — dialog will just show empty list */ }
                .collect { tournaments ->
                    _uiState.value = _uiState.value.copy(tournaments = tournaments)
                }
        }
        viewModelScope.launch {
            teamRepository.getTeams(ownerL1Id)
                .catch { /* silently ignore */ }
                .collect { teams ->
                    _uiState.value = _uiState.value.copy(teams = teams)
                }
        }
    }

    fun createMatch(
        tournamentId: String,
        homeTeamId: String,
        awayTeamId: String,
        matchDate: String,
        matchday: Int,
        startersPerTeam: Int? = null,
        substitutions: String? = null,
        periodMinutes: Int? = null,
        substitutesCount: Int? = null,
        requiresBackupGoalkeeper: Boolean? = null,
        minStaffCount: Int? = null
    ) {
        viewModelScope.launch {
            try {
                matchRepository.createMatch(
                    tournamentId = tournamentId,
                    homeTeamId = homeTeamId,
                    awayTeamId = awayTeamId,
                    matchDate = matchDate,
                    matchday = matchday,
                    startersPerTeam = startersPerTeam,
                    substitutions = substitutions,
                    periodMinutes = periodMinutes,
                    substitutesCount = substitutesCount,
                    requiresBackupGoalkeeper = requiresBackupGoalkeeper,
                    minStaffCount = minStaffCount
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

    /** Filtros client-side. Cambiar torneo limpia jornada (si ya no aplica). */
    fun filterByTournament(tournamentId: String?) {
        _uiState.value = _uiState.value.copy(
            filterTournamentId = tournamentId,
            // Si la jornada actual no existe en el nuevo torneo, limpiarla.
            filterMatchday = _uiState.value.filterMatchday?.takeIf { md ->
                tournamentId == null ||
                _uiState.value.matches.any { it.tournamentId == tournamentId && it.matchday == md }
            }
        )
    }

    fun filterByMatchday(matchday: Int?) {
        _uiState.value = _uiState.value.copy(filterMatchday = matchday)
    }

    fun filterByStatus(status: String?) {
        _uiState.value = _uiState.value.copy(filterStatus = status)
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

    /**
     * Carga rapida de resultado: usada por admin y por el arbitro asignado.
     * No requiere que el match este abierto en el dialogo de edicion completo.
     */
    fun quickScore(match: Match, homeScore: Int, awayScore: Int) {
        viewModelScope.launch {
            try {
                matchRepository.updateMatch(
                    match.copy(
                        status = com.femexfut.domain.entities.MatchStatus.FINISHED,
                        homeScore = homeScore,
                        awayScore = awayScore
                    )
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun submitEdit(
        matchDate: String,
        matchday: Int?,
        status: String,
        homeScore: Int,
        awayScore: Int,
        startersPerTeam: Int? = null,
        substitutions: String? = null,
        periodMinutes: Int? = null,
        substitutesCount: Int? = null,
        requiresBackupGoalkeeper: Boolean? = null,
        minStaffCount: Int? = null
    ) {
        val match = _uiState.value.matchToEdit ?: return
        viewModelScope.launch {
            try {
                matchRepository.updateMatch(
                    match.copy(
                        matchDate = matchDate,
                        matchday = matchday,
                        status = com.femexfut.domain.entities.MatchStatus.valueOf(status),
                        homeScore = homeScore,
                        awayScore = awayScore,
                        startersPerTeam = startersPerTeam ?: match.startersPerTeam,
                        substitutions = substitutions ?: match.substitutions,
                        periodMinutes = periodMinutes ?: match.periodMinutes,
                        substitutesCount = substitutesCount,
                        requiresBackupGoalkeeper = requiresBackupGoalkeeper ?: match.requiresBackupGoalkeeper,
                        minStaffCount = minStaffCount ?: match.minStaffCount
                    )
                )
                _uiState.value = _uiState.value.copy(matchToEdit = null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }
}
