package com.femexfut.android.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femexfut.data.repository.MatchLineupRepository
import com.femexfut.data.repository.MatchRepository
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.PlayerSuspensionRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.data.repository.TeamStaffRepository
import com.femexfut.domain.entities.LineupPlayerEntry
import com.femexfut.domain.entities.LineupPlayerRole
import com.femexfut.domain.entities.LineupStaffEntry
import com.femexfut.domain.entities.Match
import com.femexfut.domain.entities.MatchLineup
import com.femexfut.domain.entities.MatchLineupStatus
import com.femexfut.domain.entities.Player
import com.femexfut.domain.entities.PlayerPosition
import com.femexfut.domain.entities.Team
import com.femexfut.domain.entities.TeamStaff
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class MatchLineupUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val saveError: String? = null,
    val saveSuccess: Boolean = false,
    val match: Match? = null,
    val team: Team? = null,
    val opponent: Team? = null,
    val players: List<Player> = emptyList(),
    val teamStaff: List<TeamStaff> = emptyList(),
    val lineup: MatchLineup? = null,
    // Form state
    val starterIds: Set<String> = emptySet(),
    val substituteIds: Set<String> = emptySet(),
    val captainPlayerId: String? = null,
    val goalkeeperPlayerId: String? = null,
    val backupGoalkeeperId: String? = null,
    val selectedStaffIds: Set<String> = emptySet(),
    val saving: Boolean = false,
    /**
     * IDs de jugadores con suspensión activa en el equipo. La UI los muestra
     * deshabilitados (no se pueden marcar ni titulares ni suplentes). Si el
     * backend recibe igualmente uno suspendido (caso edge), responde 400.
     */
    val suspendedPlayerIds: Set<String> = emptySet(),
    /** Mensaje legible por jugador: "Suspendido hasta 2026-06-15" o "Le quedan 2 partidos". */
    val suspensionMessageByPlayer: Map<String, String> = emptyMap()
)

class MatchLineupViewModel(
    private val matchLineupRepository: MatchLineupRepository,
    private val matchRepository: MatchRepository,
    private val teamRepository: TeamRepository,
    private val playerRepository: PlayerRepository,
    private val teamStaffRepository: TeamStaffRepository,
    private val suspensionRepository: PlayerSuspensionRepository,
    private val matchId: String,
    private val teamId: String,
    private val ownerL1Id: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(MatchLineupUiState())
    val uiState: StateFlow<MatchLineupUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            try {
                // Fetch matches and find this one
                val matches = matchRepository.getMatches(ownerL1Id, null).first()
                val match = matches.firstOrNull { it.id == matchId }
                    ?: throw RuntimeException("Partido no encontrado")
                val teams = teamRepository.getTeams(ownerL1Id).first()
                val team = teams.firstOrNull { it.id == teamId }
                    ?: throw RuntimeException("Equipo no encontrado")
                val opponentId = if (match.homeTeamId == teamId) match.awayTeamId else match.homeTeamId
                val opponent = teams.firstOrNull { it.id == opponentId }
                val players = playerRepository.getPlayersByTeam(teamId).first()
                val staff = teamStaffRepository.getStaffByTeam(teamId).first()
                val lineup = try {
                    matchLineupRepository.getLineupForTeam(matchId, teamId).first()
                } catch (_: Exception) { null }

                // Suspensiones activas del equipo. Cualquier jugador acá NO puede
                // ser titular ni suplente — el UI lo deshabilita y el backend
                // también rechaza por defensa.
                val activeSuspensions = try {
                    suspensionRepository.list(activeOnly = true, teamId = teamId)
                } catch (_: Exception) { emptyList() }
                val suspendedIds = activeSuspensions.map { it.playerId }.toSet()
                val suspendedMessages = activeSuspensions.associate { susp ->
                    val msg = when {
                        susp.endsAt != null -> "Suspendido hasta ${susp.endsAt}"
                        susp.matchesRemaining != null -> "Le quedan ${susp.matchesRemaining} partido(s) de sanción"
                        else -> "Suspendido"
                    }
                    susp.playerId to msg
                }

                val starters = lineup?.players?.filter { it.role == LineupPlayerRole.STARTER }
                    ?.map { it.playerId }?.toSet() ?: emptySet()
                val subs = lineup?.players?.filter { it.role == LineupPlayerRole.SUBSTITUTE }
                    ?.map { it.playerId }?.toSet() ?: emptySet()
                val backupGk = lineup?.players?.firstOrNull {
                    it.role == LineupPlayerRole.SUBSTITUTE && it.isBackupGoalkeeper
                }?.playerId

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    match = match,
                    team = team,
                    opponent = opponent,
                    players = players,
                    teamStaff = staff,
                    lineup = lineup,
                    starterIds = starters,
                    substituteIds = subs,
                    captainPlayerId = lineup?.captainPlayerId,
                    goalkeeperPlayerId = lineup?.goalkeeperPlayerId,
                    backupGoalkeeperId = backupGk,
                    selectedStaffIds = lineup?.staff?.map { it.teamStaffId }?.toSet() ?: emptySet(),
                    suspendedPlayerIds = suspendedIds,
                    suspensionMessageByPlayer = suspendedMessages
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Error al cargar alineación"
                )
            }
        }
    }

    fun toggleStarter(playerId: String) {
        val s = _uiState.value
        // Bloqueo defensivo: si el jugador está suspendido, ignoramos el toggle.
        // La UI ya debería tener el checkbox deshabilitado, pero esto evita
        // cualquier camino accidental (deep link, restore de state, etc.).
        if (playerId in s.suspendedPlayerIds) return
        val starters = s.starterIds.toMutableSet()
        val subs = s.substituteIds.toMutableSet()
        if (playerId in starters) {
            starters -= playerId
            // si era capitán, desmarcar
            val newCaptain = if (s.captainPlayerId == playerId) null else s.captainPlayerId
            val newGk = if (s.goalkeeperPlayerId == playerId) null else s.goalkeeperPlayerId
            _uiState.value = s.copy(
                starterIds = starters,
                captainPlayerId = newCaptain,
                goalkeeperPlayerId = newGk
            )
        } else {
            // Mover de suplentes (si estaba) a titulares
            subs -= playerId
            starters += playerId
            val newBackup = if (s.backupGoalkeeperId == playerId) null else s.backupGoalkeeperId
            _uiState.value = s.copy(
                starterIds = starters,
                substituteIds = subs,
                backupGoalkeeperId = newBackup
            )
        }
    }

    fun toggleSubstitute(playerId: String) {
        val s = _uiState.value
        // Mismo bloqueo defensivo que toggleStarter.
        if (playerId in s.suspendedPlayerIds) return
        val starters = s.starterIds.toMutableSet()
        val subs = s.substituteIds.toMutableSet()
        if (playerId in subs) {
            subs -= playerId
            val newBackup = if (s.backupGoalkeeperId == playerId) null else s.backupGoalkeeperId
            _uiState.value = s.copy(substituteIds = subs, backupGoalkeeperId = newBackup)
        } else {
            starters -= playerId
            subs += playerId
            val newCaptain = if (s.captainPlayerId == playerId) null else s.captainPlayerId
            val newGk = if (s.goalkeeperPlayerId == playerId) null else s.goalkeeperPlayerId
            _uiState.value = s.copy(
                starterIds = starters,
                substituteIds = subs,
                captainPlayerId = newCaptain,
                goalkeeperPlayerId = newGk
            )
        }
    }

    fun setCaptain(playerId: String) {
        if (playerId !in _uiState.value.starterIds) return
        _uiState.value = _uiState.value.copy(captainPlayerId = playerId)
    }

    fun setGoalkeeper(playerId: String) {
        if (playerId !in _uiState.value.starterIds) return
        _uiState.value = _uiState.value.copy(goalkeeperPlayerId = playerId)
    }

    fun toggleBackupGoalkeeper(playerId: String) {
        val s = _uiState.value
        if (playerId !in s.substituteIds) return
        _uiState.value = if (s.backupGoalkeeperId == playerId) {
            s.copy(backupGoalkeeperId = null)
        } else {
            s.copy(backupGoalkeeperId = playerId)
        }
    }

    fun toggleStaff(staffId: String) {
        val s = _uiState.value
        val set = s.selectedStaffIds.toMutableSet()
        if (staffId in set) set -= staffId else set += staffId
        _uiState.value = s.copy(selectedStaffIds = set)
    }

    fun clearSaveError() {
        _uiState.value = _uiState.value.copy(saveError = null)
    }

    fun saveDraft() {
        save(MatchLineupStatus.DRAFT, validate = false)
    }

    fun saveConfirmed() {
        save(MatchLineupStatus.CONFIRMED, validate = true)
    }

    private fun save(status: MatchLineupStatus, validate: Boolean) {
        val s = _uiState.value
        val match = s.match ?: return

        if (validate) {
            val err = validateForConfirmed(s, match)
            if (err != null) {
                _uiState.value = s.copy(saveError = err)
                return
            }
        }

        val players = buildList<LineupPlayerEntry> {
            s.starterIds.forEach {
                add(LineupPlayerEntry(playerId = it, role = LineupPlayerRole.STARTER, isBackupGoalkeeper = false))
            }
            s.substituteIds.forEach {
                add(LineupPlayerEntry(
                    playerId = it,
                    role = LineupPlayerRole.SUBSTITUTE,
                    isBackupGoalkeeper = it == s.backupGoalkeeperId
                ))
            }
        }
        val staff = s.selectedStaffIds.map { LineupStaffEntry(teamStaffId = it) }

        _uiState.value = s.copy(saving = true, saveError = null)
        viewModelScope.launch {
            try {
                val saved = matchLineupRepository.saveLineup(
                    matchId = matchId,
                    teamId = teamId,
                    status = status,
                    captainPlayerId = s.captainPlayerId,
                    goalkeeperPlayerId = s.goalkeeperPlayerId,
                    players = players,
                    staff = staff
                )
                _uiState.value = _uiState.value.copy(
                    saving = false,
                    lineup = saved,
                    saveSuccess = true
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    saving = false,
                    saveError = e.message ?: "Error al guardar"
                )
            }
        }
    }

    /** Validación client-side espejo de las reglas del backend para CONFIRMED. */
    private fun validateForConfirmed(s: MatchLineupUiState, match: Match): String? {
        // Starters
        val expectedStarters = match.startersPerTeam
        if (expectedStarters != null) {
            if (s.starterIds.size != expectedStarters) {
                return "Faltan titulares: se requieren $expectedStarters (actual: ${s.starterIds.size})."
            }
        } else {
            if (s.starterIds.isEmpty()) return "Tiene que haber al menos un titular."
        }
        // Substitutes
        val expectedSubs = match.substitutesCount
        if (expectedSubs != null) {
            if (s.substituteIds.size != expectedSubs) {
                return "Cantidad de suplentes incorrecta: se requieren $expectedSubs (actual: ${s.substituteIds.size})."
            }
        } else {
            // null = libre, no validar
        }
        // Captain entre titulares
        if (s.captainPlayerId == null) return "Falta seleccionar capitán."
        if (s.captainPlayerId !in s.starterIds) return "El capitán debe ser titular."

        // Portero natural en titulares O designado entre titulares
        val playerById = s.players.associateBy { it.id }
        val gkInStarters = s.starterIds.any { id ->
            playerById[id]?.position == PlayerPosition.GK
        }
        if (!gkInStarters) {
            val designated = s.goalkeeperPlayerId
            if (designated == null || designated !in s.starterIds) {
                return "Falta portero titular: ningún jugador es portero natural y no se designó uno."
            }
        }

        // Portero suplente si requerido
        if (match.requiresBackupGoalkeeper) {
            val backupGkNatural = s.substituteIds.any { id ->
                playerById[id]?.position == PlayerPosition.GK
            }
            if (!backupGkNatural && s.backupGoalkeeperId == null) {
                return "Falta portero suplente: marcá uno entre los suplentes."
            }
        }

        // Staff mínimo
        if (s.selectedStaffIds.size < match.minStaffCount) {
            return "Falta cuerpo técnico: se requieren al menos ${match.minStaffCount} (actual: ${s.selectedStaffIds.size})."
        }

        return null
    }
}
