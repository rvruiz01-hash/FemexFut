package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.Tournament
import com.femexfut.domain.entities.TournamentFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class TournamentsUiState(
    val tournaments: List<Tournament> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val showCreateDialog: Boolean = false,
    val tournamentToEdit: Tournament? = null,
    val deleteTargetId: String? = null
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
            tournamentRepository.getTournaments(tenantId)
                .catch { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Error loading tournaments"
                    )
                }
                .collect { tournaments ->
                    _uiState.value = _uiState.value.copy(
                        tournaments = tournaments,
                        isLoading = false,
                        error = null
                    )
                }
        }
    }

    fun createTournament(
        name: String,
        format: TournamentFormat,
        startDate: String? = null,
        endDate: String? = null
    ) {
        viewModelScope.launch {
            try {
                tournamentRepository.createTournament(
                    name = name,
                    format = format,
                    startDate = startDate,
                    endDate = endDate
                )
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

    fun submitEdit(name: String, format: TournamentFormat) {
        val tournament = _uiState.value.tournamentToEdit ?: return
        viewModelScope.launch {
            try {
                tournamentRepository.updateTournament(tournament.copy(name = name, format = format))
                _uiState.value = _uiState.value.copy(tournamentToEdit = null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun showEditDialog(tournament: Tournament) {
        _uiState.value = _uiState.value.copy(tournamentToEdit = tournament)
    }

    fun closeEditDialog() {
        _uiState.value = _uiState.value.copy(tournamentToEdit = null)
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
        deleteTournament(id)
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
