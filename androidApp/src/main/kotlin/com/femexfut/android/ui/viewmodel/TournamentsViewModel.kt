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
    val deleteTargetId: String? = null,
    // Generate Fixtures: id en curso (para mostrar "Generando..." en esa card),
    // y mensaje de éxito tras completar (para snackbar).
    val generatingId: String? = null,
    val fixturesGeneratedMessage: String? = null
)

class TournamentsViewModel(
    private val tournamentRepository: TournamentRepository,
    private val ownerL1Id: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(TournamentsUiState(isLoading = true))
    val uiState: StateFlow<TournamentsUiState> = _uiState.asStateFlow()

    init {
        loadTournaments()
    }

    private fun loadTournaments() {
        viewModelScope.launch {
            tournamentRepository.getTournaments(ownerL1Id)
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
        endDate: String? = null,
        startersPerTeam: Int? = 11,
        substitutions: String = "3",
        periodMinutes: Int = 45,
        substitutesCount: Int? = 7,
        requiresBackupGoalkeeper: Boolean = true,
        minStaffCount: Int = 1
    ) {
        viewModelScope.launch {
            try {
                tournamentRepository.createTournament(
                    name = name,
                    format = format,
                    startDate = startDate,
                    endDate = endDate,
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

    fun deleteTournament(id: String) {
        viewModelScope.launch {
            try {
                tournamentRepository.deleteTournament(id)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    fun submitEdit(
        name: String,
        format: TournamentFormat,
        startersPerTeam: Int? = null,
        substitutions: String? = null,
        periodMinutes: Int? = null,
        substitutesCount: Int? = null,
        requiresBackupGoalkeeper: Boolean? = null,
        minStaffCount: Int? = null
    ) {
        val tournament = _uiState.value.tournamentToEdit ?: return
        viewModelScope.launch {
            try {
                tournamentRepository.updateTournament(
                    tournament.copy(
                        name = name,
                        format = format,
                        startersPerTeam = startersPerTeam ?: tournament.startersPerTeam,
                        substitutions = substitutions ?: tournament.substitutions,
                        periodMinutes = periodMinutes ?: tournament.periodMinutes,
                        substitutesCount = substitutesCount,
                        requiresBackupGoalkeeper = requiresBackupGoalkeeper ?: tournament.requiresBackupGoalkeeper,
                        minStaffCount = minStaffCount ?: tournament.minStaffCount
                    )
                )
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

    /**
     * Genera fixtures pidiendo override explícito de los 3 valores
     * (titulares / sustituciones / duración por tiempo). Pensado para el
     * modal "Generar Jornadas" donde el user los define forzosamente.
     */
    fun generateFixtures(
        tournamentId: String,
        startersPerTeam: Int?,
        substitutions: String,
        periodMinutes: Int,
        substitutesCount: Int? = null,
        requiresBackupGoalkeeper: Boolean? = null,
        minStaffCount: Int? = null
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(generatingId = tournamentId, error = null)
            try {
                val count = tournamentRepository.generateFixtures(
                    tournamentId = tournamentId,
                    doubleRound = true,
                    startersPerTeam = startersPerTeam,
                    substitutions = substitutions,
                    periodMinutes = periodMinutes,
                    substitutesCount = substitutesCount,
                    requiresBackupGoalkeeper = requiresBackupGoalkeeper,
                    minStaffCount = minStaffCount
                )
                _uiState.value = _uiState.value.copy(
                    generatingId = null,
                    fixturesGeneratedMessage = "Se generaron $count partidos"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    generatingId = null,
                    error = e.message ?: "Error al generar jornadas"
                )
            }
        }
    }

    fun consumeFixturesMessage() {
        _uiState.value = _uiState.value.copy(fixturesGeneratedMessage = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
