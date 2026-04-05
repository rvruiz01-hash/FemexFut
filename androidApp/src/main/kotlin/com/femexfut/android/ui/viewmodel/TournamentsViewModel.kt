package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.SyncStatus
import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TournamentsUiState(
    val tournaments: List<Tournament> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showCreateDialog: Boolean = false
)

class TournamentsViewModel(
    private val tournamentRepository: TournamentRepository,
    private val tenantId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(TournamentsUiState(isLoading = true))
    val uiState: StateFlow<TournamentsUiState> = _uiState.asStateFlow()

    init {
        loadTournaments()
    }

    private fun loadTournaments() {
        viewModelScope.launch {
            tournamentRepository.getTournaments(tenantId).collect { tournaments ->
                _uiState.value = _uiState.value.copy(
                    tournaments = tournaments,
                    isLoading = false
                )
            }
        }
    }

    fun createTournament(
        name: String,
        format: TournamentFormat,
        startDate: String?,
        endDate: String?
    ) {
        viewModelScope.launch {
            try {
                val tournament = Tournament(
                    id = generateId(),
                    tenantId = tenantId,
                    name = name,
                    format = format,
                    startDate = startDate,
                    endDate = endDate,
                    syncStatus = SyncStatus.PENDING
                )
                tournamentRepository.insertTournament(tournament)
                _uiState.value = _uiState.value.copy(showCreateDialog = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun deleteTournament(id: String) {
        viewModelScope.launch {
            try {
                tournamentRepository.deleteTournament(id)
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
