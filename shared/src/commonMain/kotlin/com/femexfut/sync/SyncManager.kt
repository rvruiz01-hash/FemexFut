package com.femexfut.sync

import com.femexfut.data.repository.MatchRepository
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.domain.entities.*
import com.femexfut.network.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.Clock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class SyncState {
    IDLE, SYNCING, ERROR, SUCCESS
}

/**
 * SyncManager implements offline-first sync with last-write-wins strategy.
 *
 * Flow:
 * 1. PUSH: Send all local PENDING changes to server
 * 2. PULL: Get all server changes since last known version
 * 3. Apply pulled changes to local SQLite
 * 4. Mark pushed items as SYNCED
 */
class SyncManager(
    private val syncApi: SyncApi,
    private val teamRepository: TeamRepository,
    private val playerRepository: PlayerRepository,
    private val tournamentRepository: TournamentRepository,
    private val matchRepository: MatchRepository
) {
    private val _syncState = MutableStateFlow(SyncState.IDLE)
    val syncState: StateFlow<SyncState> = _syncState

    private val _lastSyncTime = MutableStateFlow<String?>(null)
    val lastSyncTime: StateFlow<String?> = _lastSyncTime

    private val _syncProgress = MutableStateFlow("")
    val syncProgress: StateFlow<String> = _syncProgress

    // Track last known server versions per table
    private val lastKnownVersions = mutableMapOf<String, Long>(
        "teams" to 0L,
        "players" to 0L,
        "tournaments" to 0L,
        "matches" to 0L,
        "match_events" to 0L
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun performSync() {
        if (_syncState.value == SyncState.SYNCING) return

        _syncState.value = SyncState.SYNCING
        try {
            // Phase 1: Push local changes
            _syncProgress.value = "Enviando cambios locales..."
            pushLocalChanges()

            // Phase 2: Pull remote changes
            _syncProgress.value = "Descargando cambios del servidor..."
            pullRemoteChanges()

            _lastSyncTime.value = Clock.System.now().toString()
            _syncProgress.value = "Sincronización completada"
            _syncState.value = SyncState.SUCCESS
        } catch (e: Exception) {
            _syncProgress.value = "Error: ${e.message}"
            _syncState.value = SyncState.ERROR
        }
    }

    // ── PUSH: Send pending local changes to server ──

    private suspend fun pushLocalChanges() {
        pushTeams()
        pushPlayers()
        pushTournaments()
        pushMatches()
        pushMatchEvents()
    }

    private suspend fun pushTeams() {
        val pending = teamRepository.getPendingSyncTeams()
        if (pending.isEmpty()) return

        val operations = pending.map { team ->
            SyncOperationDto(
                type = if (team.isDeleted) "delete" else "upsert",
                id = team.id,
                data = json.encodeToString(team),
                clientVersion = team.syncVersion
            )
        }

        when (val result = syncApi.pushChanges(SyncPushRequest("teams", operations))) {
            is NetworkResult.Success -> {
                // Mark successfully pushed items as synced
                val response = result.data
                val conflictIds = response.conflicts.map { it.id }.toSet()
                pending.filter { it.id !in conflictIds }.forEach { team ->
                    teamRepository.markAsSynced(team.id, team.syncVersion + 1)
                }
                // Handle conflicts with last-write-wins (server wins)
                response.conflicts.forEach { conflict ->
                    val serverTeam = json.decodeFromString<Team>(conflict.serverData)
                    teamRepository.insertTeam(serverTeam.copy(syncStatus = SyncStatus.SYNCED))
                }
            }
            is NetworkResult.Error -> throw Exception("Push teams failed: ${result.message}")
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    private suspend fun pushPlayers() {
        val pending = playerRepository.getPendingSyncPlayers()
        if (pending.isEmpty()) return

        val operations = pending.map { player ->
            SyncOperationDto(
                type = if (player.isDeleted) "delete" else "upsert",
                id = player.id,
                data = json.encodeToString(player),
                clientVersion = player.syncVersion
            )
        }

        when (val result = syncApi.pushChanges(SyncPushRequest("players", operations))) {
            is NetworkResult.Success -> {
                val conflictIds = result.data.conflicts.map { it.id }.toSet()
                pending.filter { it.id !in conflictIds }.forEach { player ->
                    playerRepository.markAsSynced(player.id, player.syncVersion + 1)
                }
            }
            is NetworkResult.Error -> throw Exception("Push players failed: ${result.message}")
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    private suspend fun pushTournaments() {
        val pending = tournamentRepository.getPendingSyncTournaments()
        if (pending.isEmpty()) return

        val operations = pending.map { tournament ->
            SyncOperationDto(
                type = if (tournament.isDeleted) "delete" else "upsert",
                id = tournament.id,
                data = json.encodeToString(tournament),
                clientVersion = tournament.syncVersion
            )
        }

        when (val result = syncApi.pushChanges(SyncPushRequest("tournaments", operations))) {
            is NetworkResult.Success -> {
                val conflictIds = result.data.conflicts.map { it.id }.toSet()
                pending.filter { it.id !in conflictIds }.forEach { t ->
                    tournamentRepository.markAsSynced(t.id, t.syncVersion + 1)
                }
            }
            is NetworkResult.Error -> throw Exception("Push tournaments failed: ${result.message}")
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    private suspend fun pushMatches() {
        val pending = matchRepository.getPendingSyncMatches()
        if (pending.isEmpty()) return

        val operations = pending.map { match ->
            SyncOperationDto(
                type = if (match.isDeleted) "delete" else "upsert",
                id = match.id,
                data = json.encodeToString(match),
                clientVersion = match.syncVersion
            )
        }

        when (val result = syncApi.pushChanges(SyncPushRequest("matches", operations))) {
            is NetworkResult.Success -> {
                val conflictIds = result.data.conflicts.map { it.id }.toSet()
                pending.filter { it.id !in conflictIds }.forEach { m ->
                    matchRepository.markMatchAsSynced(m.id, m.syncVersion + 1)
                }
            }
            is NetworkResult.Error -> throw Exception("Push matches failed: ${result.message}")
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    private suspend fun pushMatchEvents() {
        val pending = matchRepository.getPendingSyncEvents()
        if (pending.isEmpty()) return

        val operations = pending.map { event ->
            SyncOperationDto(
                type = if (event.isDeleted) "delete" else "upsert",
                id = event.id,
                data = json.encodeToString(event),
                clientVersion = event.syncVersion
            )
        }

        when (val result = syncApi.pushChanges(SyncPushRequest("match_events", operations))) {
            is NetworkResult.Success -> {
                val conflictIds = result.data.conflicts.map { it.id }.toSet()
                pending.filter { it.id !in conflictIds }.forEach { e ->
                    matchRepository.markEventAsSynced(e.id, e.syncVersion + 1)
                }
            }
            is NetworkResult.Error -> throw Exception("Push match events failed: ${result.message}")
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    // ── PULL: Download server changes and apply locally ──

    private suspend fun pullRemoteChanges() {
        pullTable("teams") { changes, _ -> applyTeamChanges(changes) }
        pullTable("players") { changes, _ -> applyPlayerChanges(changes) }
        pullTable("tournaments") { changes, _ -> applyTournamentChanges(changes) }
        pullTable("matches") { changes, _ -> applyMatchChanges(changes) }
        pullTable("match_events") { changes, _ -> applyMatchEventChanges(changes) }
    }

    private suspend fun pullTable(
        table: String,
        applyChanges: suspend (List<String>, Long) -> Unit
    ) {
        val sinceVersion = lastKnownVersions[table] ?: 0L

        when (val result = syncApi.pullChanges(table, sinceVersion)) {
            is NetworkResult.Success -> {
                val response = result.data
                if (response.changes.isNotEmpty()) {
                    applyChanges(response.changes, response.latestVersion)
                }
                lastKnownVersions[table] = response.latestVersion
            }
            is NetworkResult.Error -> throw Exception("Pull $table failed: ${result.message}")
            is NetworkResult.Loading -> { /* no-op */ }
        }
    }

    private suspend fun applyTeamChanges(changes: List<String>) {
        changes.forEach { jsonStr ->
            try {
                val team = json.decodeFromString<Team>(jsonStr)
                teamRepository.insertTeam(team.copy(syncStatus = SyncStatus.SYNCED))
            } catch (_: Exception) { /* skip malformed entries */ }
        }
    }

    private suspend fun applyPlayerChanges(changes: List<String>) {
        changes.forEach { jsonStr ->
            try {
                val player = json.decodeFromString<Player>(jsonStr)
                playerRepository.insertPlayer(player.copy(syncStatus = SyncStatus.SYNCED))
            } catch (_: Exception) { /* skip malformed entries */ }
        }
    }

    private suspend fun applyTournamentChanges(changes: List<String>) {
        changes.forEach { jsonStr ->
            try {
                val tournament = json.decodeFromString<Tournament>(jsonStr)
                tournamentRepository.insertTournament(tournament.copy(syncStatus = SyncStatus.SYNCED))
            } catch (_: Exception) { /* skip malformed entries */ }
        }
    }

    private suspend fun applyMatchChanges(changes: List<String>) {
        changes.forEach { jsonStr ->
            try {
                val match = json.decodeFromString<Match>(jsonStr)
                matchRepository.insertMatch(match.copy(syncStatus = SyncStatus.SYNCED))
            } catch (_: Exception) { /* skip malformed entries */ }
        }
    }

    private suspend fun applyMatchEventChanges(changes: List<String>) {
        changes.forEach { jsonStr ->
            try {
                val event = json.decodeFromString<MatchEvent>(jsonStr)
                matchRepository.insertMatchEvent(event.copy(syncStatus = SyncStatus.SYNCED))
            } catch (_: Exception) { /* skip malformed entries */ }
        }
    }
}
