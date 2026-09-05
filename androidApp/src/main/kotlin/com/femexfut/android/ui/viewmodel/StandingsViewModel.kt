package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.Tournament
import com.femexfut.network.NetworkResult
import com.femexfut.network.StandingRow
import com.femexfut.network.TournamentApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class StandingsUiState(
    val tournaments: List<Tournament> = emptyList(),
    val selectedTournamentId: String? = null,
    val standings: List<StandingRow> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

class StandingsViewModel(
    private val tournamentRepository: TournamentRepository,
    private val tournamentApi: TournamentApi,
    private val ownerL1Id: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(StandingsUiState(isLoading = true))
    val uiState: StateFlow<StandingsUiState> = _uiState.asStateFlow()

    init {
        loadTournaments()
    }

    private fun loadTournaments() {
        viewModelScope.launch {
            tournamentRepository.getTournaments(ownerL1Id)
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Error al cargar torneos"
                    )
                }
                .collect { tournaments ->
                    val current = _uiState.value
                    val newSelected = current.selectedTournamentId
                        ?: tournaments.firstOrNull()?.id
                    _uiState.value = current.copy(
                        tournaments = tournaments,
                        selectedTournamentId = newSelected,
                        isLoading = false
                    )
                    if (newSelected != null && current.selectedTournamentId == null) {
                        fetchStandings(newSelected)
                    }
                }
        }
    }

    fun selectTournament(id: String) {
        _uiState.value = _uiState.value.copy(selectedTournamentId = id, standings = emptyList())
        fetchStandings(id)
    }

    private fun fetchStandings(tournamentId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            when (val result = tournamentApi.getStandings(tournamentId)) {
                is NetworkResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        standings = result.data,
                        isLoading = false
                    )
                }
                is NetworkResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = result.message
                    )
                }
                is NetworkResult.Loading -> { /* no-op */ }
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
