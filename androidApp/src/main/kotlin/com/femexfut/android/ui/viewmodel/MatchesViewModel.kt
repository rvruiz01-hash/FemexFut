package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.MatchRepository
import com.femexfut.domain.entities.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MatchesUiState(
    val matches: List<Match> = emptyList(),
    val selectedMatch: Match? = null,
    val matchEvents: List<MatchEvent> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedTournamentId: String? = null
)

class MatchesViewModel(
    private val matchRepository: MatchRepository,
    private val tenantId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(MatchesUiState(isLoading = true))
    val uiState: StateFlow<MatchesUiState> = _uiState.asStateFlow()

    init {
        loadMatches()
    }

    private fun loadMatches() {
        viewModelScope.launch {
            matchRepository.getMatches(
                tenantId = tenantId,
                tournamentId = _uiState.value.selectedTournamentId
            ).collect { matches ->
                _uiState.value = _uiState.value.copy(
                    matches = matches,
                    isLoading = false
                )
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

    fun selectMatch(matchId: String) {
        viewModelScope.launch {
            matchRepository.getMatchById(matchId).collect { match ->
                _uiState.value = _uiState.value.copy(selectedMatch = match)
            }
        }
        viewModelScope.launch {
            matchRepository.getMatchEvents(matchId).collect { events ->
                _uiState.value = _uiState.value.copy(matchEvents = events)
            }
        }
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
                val match = Match(
                    id = generateId(),
                    tenantId = tenantId,
                    tournamentId = tournamentId,
                    homeTeamId = homeTeamId,
                    awayTeamId = awayTeamId,
                    matchDate = matchDate,
                    matchday = matchday,
                    syncStatus = SyncStatus.PENDING
                )
                matchRepository.insertMatch(match)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun addEvent(
        matchId: String,
        type: EventType,
        teamId: String,
        playerId: String?,
        minute: Int
    ) {
        viewModelScope.launch {
            try {
                val event = MatchEvent(
                    id = generateId(),
                    matchId = matchId,
                    type = type,
                    playerId = playerId,
                    teamId = teamId,
                    minute = minute,
                    syncStatus = SyncStatus.PENDING
                )
                matchRepository.insertMatchEvent(event)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun updateScore(match: Match, homeScore: Int, awayScore: Int) {
        viewModelScope.launch {
            try {
                matchRepository.updateMatch(
                    match.copy(
                        homeScore = homeScore,
                        awayScore = awayScore,
                        status = MatchStatus.LIVE
                    )
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    private fun generateId(): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return (1..24).map { chars.random() }.joinToString("")
    }
}
