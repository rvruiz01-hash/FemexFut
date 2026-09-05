package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.MatchLineupRepository
import com.femexfut.data.repository.MatchRepository
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.RefereeSheetRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.RefereeEvent
import com.femexfut.domain.entities.RefereeSheet
import com.femexfut.domain.entities.RefereeSheetStatus
import com.femexfut.domain.entities.Team
import com.femexfut.network.RefereeEventRequestDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class RefereeSheetUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val actionError: String? = null,
    val saving: Boolean = false,
    val sheet: RefereeSheet? = null,
    val match: Match? = null,
    val homeTeam: Team? = null,
    val awayTeam: Team? = null,
    val homePlayers: List<Player> = emptyList(),
    val awayPlayers: List<Player> = emptyList()
)

/**
 * ViewModel para la pantalla de Cédula Arbitral.
 *
 * Carga sheet + match + lineups (jugadores de cada equipo) para que el árbitro
 * pueda elegir jugadores al cargar eventos. Permisos client-side se derivan
 * de status + rol del current user.
 */
class RefereeSheetViewModel(
    private val refereeSheetRepository: RefereeSheetRepository,
    private val matchRepository: MatchRepository,
    private val teamRepository: TeamRepository,
    private val playerRepository: PlayerRepository,
    @Suppress("UNUSED_PARAMETER") private val matchLineupRepository: MatchLineupRepository,
    private val matchId: String,
    private val ownerL1Id: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(RefereeSheetUiState())
    val uiState: StateFlow<RefereeSheetUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            try {
                val matches = matchRepository.getMatches(ownerL1Id, null).first()
                val match = matches.firstOrNull { it.id == matchId }
                    ?: throw RuntimeException("Partido no encontrado")
                val teams = teamRepository.getTeams(ownerL1Id).first()
                val homeTeam = teams.firstOrNull { it.id == match.homeTeamId }
                val awayTeam = teams.firstOrNull { it.id == match.awayTeamId }
                val homePlayers = try { playerRepository.getPlayersByTeam(match.homeTeamId).first() } catch (_: Exception) { emptyList() }
                val awayPlayers = try { playerRepository.getPlayersByTeam(match.awayTeamId).first() } catch (_: Exception) { emptyList() }
                val sheet = refereeSheetRepository.getSheet(matchId).first()

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    sheet = sheet,
                    match = match,
                    homeTeam = homeTeam,
                    awayTeam = awayTeam,
                    homePlayers = homePlayers,
                    awayPlayers = awayPlayers
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = e.message ?: "Error al cargar")
            }
        }
    }

    fun clearActionError() {
        _uiState.value = _uiState.value.copy(actionError = null)
    }

    fun playersOfTeam(teamId: String): List<Player> {
        val s = _uiState.value
        return when (teamId) {
            s.match?.homeTeamId -> s.homePlayers
            s.match?.awayTeamId -> s.awayPlayers
            else -> emptyList()
        }
    }

    fun addEvent(request: RefereeEventRequestDto) {
        runAction("Error al agregar evento") {
            refereeSheetRepository.addEvent(matchId, request)
            refresh()
        }
    }

    fun updateEvent(eventId: String, request: RefereeEventRequestDto) {
        runAction("Error al editar evento") {
            refereeSheetRepository.updateEvent(matchId, eventId, request)
            refresh()
        }
    }

    fun deleteEvent(event: RefereeEvent) {
        runAction("Error al eliminar evento") {
            refereeSheetRepository.deleteEvent(matchId, event.id)
            refresh()
        }
    }

    fun saveSummary(summaryNotes: String?, captainHome: String?, captainAway: String?) {
        runAction("Error al guardar el resumen") {
            refereeSheetRepository.update(matchId, summaryNotes, captainHome, captainAway)
            refresh()
        }
    }

    fun close(
        summaryNotes: String?,
        captainHome: String?,
        captainAway: String?,
        signatureReferee: String? = null,
        signatureHomeCaptain: String? = null,
        signatureAwayCaptain: String? = null
    ) {
        runAction("Error al cerrar la cédula") {
            refereeSheetRepository.close(
                matchId, summaryNotes, captainHome, captainAway,
                signatureReferee, signatureHomeCaptain, signatureAwayCaptain
            )
            refresh()
        }
    }

    fun saveSignatures(
        signatureReferee: String? = null,
        signatureHomeCaptain: String? = null,
        signatureAwayCaptain: String? = null
    ) {
        runAction("Error al guardar la firma") {
            refereeSheetRepository.saveSignatures(matchId, signatureReferee, signatureHomeCaptain, signatureAwayCaptain)
            refresh()
        }
    }

    fun markDefault(reason: String) {
        runAction("Error al marcar DEFAULT") {
            refereeSheetRepository.markDefault(matchId, reason)
            refresh()
        }
    }

    fun reopen() {
        runAction("Error al reabrir la cédula") {
            refereeSheetRepository.reopen(matchId)
            refresh()
        }
    }

    private fun runAction(errPrefix: String, block: suspend () -> Unit) {
        _uiState.value = _uiState.value.copy(saving = true, actionError = null)
        viewModelScope.launch {
            try {
                block()
                _uiState.value = _uiState.value.copy(saving = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(saving = false, actionError = "$errPrefix: ${e.message}")
            }
        }
    }

    private suspend fun refresh() {
        try {
            val sheet = refereeSheetRepository.getSheet(matchId).first()
            _uiState.value = _uiState.value.copy(sheet = sheet)
        } catch (_: Exception) { /* keep prior state */ }
    }
}

/** Helper para la UI: si el actor puede editar dada el estado + rol. */
fun canEditSheet(status: RefereeSheetStatus?, userRole: String?, isAssignedReferee: Boolean): Boolean {
    val isAdmin = userRole == "ADMIN_L1" || userRole == "ADMIN_L2" || userRole == "SUPER_ADMIN"
    if (isAdmin) return true
    if (userRole == "ARBITRO" && isAssignedReferee &&
        (status == RefereeSheetStatus.PENDING || status == RefereeSheetStatus.IN_REVIEW)) return true
    return false
}

fun canReopenSheet(userRole: String?): Boolean {
    return userRole == "ADMIN_L1" || userRole == "ADMIN_L2" || userRole == "SUPER_ADMIN"
}
