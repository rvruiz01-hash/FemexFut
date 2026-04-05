package com.femexfut.services

import com.femexfut.models.*
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
data class SyncPullResult(
    val table: String,
    val changes: List<String>,
    val latestVersion: Long
)

@Serializable
data class SyncPushResult(
    val table: String,
    val accepted: Int,
    val conflicts: List<SyncConflictResult> = emptyList()
)

@Serializable
data class SyncConflictResult(
    val id: String,
    val clientVersion: Long,
    val serverVersion: Long,
    val serverData: String
)

class SyncService {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Pull changes from a specific table where sync_version > sinceVersion
     * filtered by tenantId. Returns JSON representations of changed rows.
     */
    fun pullChanges(table: String, tenantId: String, sinceVersion: Long): SyncPullResult = transaction {
        when (table) {
            "teams" -> pullTeams(tenantId, sinceVersion)
            "players" -> pullPlayers(tenantId, sinceVersion)
            "tournaments" -> pullTournaments(tenantId, sinceVersion)
            "matches" -> pullMatches(tenantId, sinceVersion)
            "match_events" -> pullMatchEvents(tenantId, sinceVersion)
            else -> throw IllegalArgumentException("Unknown table: $table")
        }
    }

    /**
     * Push changes from client to server.
     * Uses last-write-wins: if serverVersion > clientVersion, it's a conflict.
     */
    fun pushChanges(table: String, tenantId: String, operations: List<SyncOperationData>): SyncPushResult = transaction {
        var accepted = 0
        val conflicts = mutableListOf<SyncConflictResult>()
        val now = OffsetDateTime.now()

        for (op in operations) {
            when (table) {
                "teams" -> {
                    val existing = Teams.selectAll().where { Teams.id eq UUID.fromString(op.id) }.firstOrNull()
                    if (existing != null && existing[Teams.syncVersion] > op.clientVersion) {
                        conflicts.add(SyncConflictResult(
                            id = op.id,
                            clientVersion = op.clientVersion,
                            serverVersion = existing[Teams.syncVersion],
                            serverData = teamRowToJson(existing)
                        ))
                    } else {
                        applyTeamOperation(op, tenantId, now)
                        accepted++
                    }
                }
                "players" -> {
                    val existing = Players.selectAll().where { Players.id eq UUID.fromString(op.id) }.firstOrNull()
                    if (existing != null && existing[Players.syncVersion] > op.clientVersion) {
                        conflicts.add(SyncConflictResult(
                            id = op.id,
                            clientVersion = op.clientVersion,
                            serverVersion = existing[Players.syncVersion],
                            serverData = playerRowToJson(existing)
                        ))
                    } else {
                        applyPlayerOperation(op, tenantId, now)
                        accepted++
                    }
                }
                "tournaments" -> {
                    val existing = Tournaments.selectAll().where { Tournaments.id eq UUID.fromString(op.id) }.firstOrNull()
                    if (existing != null && existing[Tournaments.syncVersion] > op.clientVersion) {
                        conflicts.add(SyncConflictResult(
                            id = op.id,
                            clientVersion = op.clientVersion,
                            serverVersion = existing[Tournaments.syncVersion],
                            serverData = tournamentRowToJson(existing)
                        ))
                    } else {
                        applyTournamentOperation(op, tenantId, now)
                        accepted++
                    }
                }
                "matches" -> {
                    val existing = Matches.selectAll().where { Matches.id eq UUID.fromString(op.id) }.firstOrNull()
                    if (existing != null && existing[Matches.syncVersion] > op.clientVersion) {
                        conflicts.add(SyncConflictResult(
                            id = op.id,
                            clientVersion = op.clientVersion,
                            serverVersion = existing[Matches.syncVersion],
                            serverData = matchRowToJson(existing)
                        ))
                    } else {
                        applyMatchOperation(op, tenantId, now)
                        accepted++
                    }
                }
                "match_events" -> {
                    val existing = MatchEvents.selectAll().where { MatchEvents.id eq UUID.fromString(op.id) }.firstOrNull()
                    if (existing != null && existing[MatchEvents.syncVersion] > op.clientVersion) {
                        conflicts.add(SyncConflictResult(
                            id = op.id,
                            clientVersion = op.clientVersion,
                            serverVersion = existing[MatchEvents.syncVersion],
                            serverData = matchEventRowToJson(existing)
                        ))
                    } else {
                        applyMatchEventOperation(op, now)
                        accepted++
                    }
                }
            }
        }

        SyncPushResult(table = table, accepted = accepted, conflicts = conflicts)
    }

    // ── Pull helpers ──

    private fun pullTeams(tenantId: String, since: Long): SyncPullResult {
        val tid = UUID.fromString(tenantId)
        val rows = Teams.selectAll().where {
            (Teams.tenantId eq tid) and (Teams.syncVersion greater since)
        }.toList()

        val changes = rows.map { teamRowToJson(it) }
        val latest = rows.maxOfOrNull { it[Teams.syncVersion] } ?: since

        return SyncPullResult("teams", changes, latest)
    }

    private fun pullPlayers(tenantId: String, since: Long): SyncPullResult {
        val tid = UUID.fromString(tenantId)
        val rows = Players.selectAll().where {
            (Players.tenantId eq tid) and (Players.syncVersion greater since)
        }.toList()

        val changes = rows.map { playerRowToJson(it) }
        val latest = rows.maxOfOrNull { it[Players.syncVersion] } ?: since

        return SyncPullResult("players", changes, latest)
    }

    private fun pullTournaments(tenantId: String, since: Long): SyncPullResult {
        val tid = UUID.fromString(tenantId)
        val rows = Tournaments.selectAll().where {
            (Tournaments.tenantId eq tid) and (Tournaments.syncVersion greater since)
        }.toList()

        val changes = rows.map { tournamentRowToJson(it) }
        val latest = rows.maxOfOrNull { it[Tournaments.syncVersion] } ?: since

        return SyncPullResult("tournaments", changes, latest)
    }

    private fun pullMatches(tenantId: String, since: Long): SyncPullResult {
        val tid = UUID.fromString(tenantId)
        val rows = Matches.selectAll().where {
            (Matches.tenantId eq tid) and (Matches.syncVersion greater since)
        }.toList()

        val changes = rows.map { matchRowToJson(it) }
        val latest = rows.maxOfOrNull { it[Matches.syncVersion] } ?: since

        return SyncPullResult("matches", changes, latest)
    }

    private fun pullMatchEvents(tenantId: String, since: Long): SyncPullResult {
        // Match events don't have tenantId directly, so join through matches
        val rows = (MatchEvents innerJoin Matches).selectAll().where {
            (Matches.tenantId eq UUID.fromString(tenantId)) and (MatchEvents.syncVersion greater since)
        }.toList()

        val changes = rows.map { matchEventRowToJson(it) }
        val latest = rows.maxOfOrNull { it[MatchEvents.syncVersion] } ?: since

        return SyncPullResult("match_events", changes, latest)
    }

    // ── Apply push operations ──

    private fun applyTeamOperation(op: SyncOperationData, tenantId: String, now: OffsetDateTime) {
        val id = UUID.fromString(op.id)
        val tid = UUID.fromString(tenantId)
        val data = json.parseToJsonElement(op.data).jsonObject

        if (op.type == "delete") {
            Teams.update({ Teams.id eq id }) {
                it[isDeleted] = true
                it[updatedAt] = now
                it[lastModifiedAt] = now
                it[syncVersion] = op.clientVersion + 1
            }
        } else {
            val existing = Teams.selectAll().where { Teams.id eq id }.firstOrNull()
            if (existing == null) {
                Teams.insert {
                    it[Teams.id] = id
                    it[Teams.tenantId] = tid
                    it[name] = data.str("name")
                    it[shortName] = data.strOrNull("shortName")
                    it[logoUrl] = data.strOrNull("logoUrl")
                    it[colors] = data.strOrNull("colors") ?: "{}"
                    it[delegateId] = data.strOrNull("delegateId")?.let { UUID.fromString(it) }
                    it[isActive] = data.strOrNull("isActive")?.toBooleanStrictOrNull() ?: true
                    it[createdAt] = now
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                    it[isDeleted] = false
                }
            } else {
                Teams.update({ Teams.id eq id }) {
                    it[name] = data.str("name")
                    it[shortName] = data.strOrNull("shortName")
                    it[logoUrl] = data.strOrNull("logoUrl")
                    it[colors] = data.strOrNull("colors") ?: "{}"
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                }
            }
        }
    }

    private fun applyPlayerOperation(op: SyncOperationData, tenantId: String, now: OffsetDateTime) {
        val id = UUID.fromString(op.id)
        val tid = UUID.fromString(tenantId)
        val data = json.parseToJsonElement(op.data).jsonObject

        if (op.type == "delete") {
            Players.update({ Players.id eq id }) {
                it[isDeleted] = true
                it[updatedAt] = now
                it[syncVersion] = op.clientVersion + 1
            }
        } else {
            val existing = Players.selectAll().where { Players.id eq id }.firstOrNull()
            if (existing == null) {
                Players.insert {
                    it[Players.id] = id
                    it[Players.tenantId] = tid
                    it[teamId] = UUID.fromString(data.str("teamId"))
                    it[name] = data.str("name")
                    it[jerseyNumber] = data.strOrNull("jerseyNumber")?.toIntOrNull()
                    it[position] = data.str("position")
                    it[curp] = data.strOrNull("curp")
                    it[isActive] = true
                    it[createdAt] = now
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                    it[isDeleted] = false
                }
            } else {
                Players.update({ Players.id eq id }) {
                    it[name] = data.str("name")
                    it[jerseyNumber] = data.strOrNull("jerseyNumber")?.toIntOrNull()
                    it[position] = data.str("position")
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                }
            }
        }
    }

    private fun applyTournamentOperation(op: SyncOperationData, tenantId: String, now: OffsetDateTime) {
        val id = UUID.fromString(op.id)
        val tid = UUID.fromString(tenantId)
        val data = json.parseToJsonElement(op.data).jsonObject

        if (op.type == "delete") {
            Tournaments.update({ Tournaments.id eq id }) {
                it[isDeleted] = true
                it[updatedAt] = now
                it[syncVersion] = op.clientVersion + 1
            }
        } else {
            val existing = Tournaments.selectAll().where { Tournaments.id eq id }.firstOrNull()
            if (existing == null) {
                Tournaments.insert {
                    it[Tournaments.id] = id
                    it[Tournaments.tenantId] = tid
                    it[name] = data.str("name")
                    it[format] = data.strOrNull("format") ?: "LEAGUE"
                    it[status] = data.strOrNull("status") ?: "DRAFT"
                    it[rules] = data.strOrNull("rules") ?: "{}"
                    it[createdAt] = now
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                    it[isDeleted] = false
                }
            } else {
                Tournaments.update({ Tournaments.id eq id }) {
                    it[name] = data.str("name")
                    it[format] = data.strOrNull("format") ?: "LEAGUE"
                    it[status] = data.strOrNull("status") ?: "DRAFT"
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                }
            }
        }
    }

    private fun applyMatchOperation(op: SyncOperationData, tenantId: String, now: OffsetDateTime) {
        val id = UUID.fromString(op.id)
        val data = json.parseToJsonElement(op.data).jsonObject

        if (op.type == "delete") {
            Matches.update({ Matches.id eq id }) {
                it[isDeleted] = true
                it[updatedAt] = now
                it[syncVersion] = op.clientVersion + 1
            }
        } else {
            val existing = Matches.selectAll().where { Matches.id eq id }.firstOrNull()
            if (existing == null) {
                Matches.insert {
                    it[Matches.id] = id
                    it[Matches.tenantId] = UUID.fromString(tenantId)
                    it[tournamentId] = UUID.fromString(data.str("tournamentId"))
                    it[homeTeamId] = UUID.fromString(data.str("homeTeamId"))
                    it[awayTeamId] = UUID.fromString(data.str("awayTeamId"))
                    it[matchDate] = now
                    it[homeScore] = data.strOrNull("homeScore")?.toIntOrNull() ?: 0
                    it[awayScore] = data.strOrNull("awayScore")?.toIntOrNull() ?: 0
                    it[status] = data.strOrNull("status") ?: "SCHEDULED"
                    it[matchday] = data.strOrNull("matchday")?.toIntOrNull()
                    it[createdAt] = now
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                    it[isDeleted] = false
                }
            } else {
                Matches.update({ Matches.id eq id }) {
                    it[homeScore] = data.strOrNull("homeScore")?.toIntOrNull() ?: 0
                    it[awayScore] = data.strOrNull("awayScore")?.toIntOrNull() ?: 0
                    it[status] = data.strOrNull("status") ?: "SCHEDULED"
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                }
            }
        }
    }

    private fun applyMatchEventOperation(op: SyncOperationData, now: OffsetDateTime) {
        val id = UUID.fromString(op.id)
        val data = json.parseToJsonElement(op.data).jsonObject

        if (op.type == "delete") {
            MatchEvents.update({ MatchEvents.id eq id }) {
                it[isDeleted] = true
                it[updatedAt] = now
                it[syncVersion] = op.clientVersion + 1
            }
        } else {
            val existing = MatchEvents.selectAll().where { MatchEvents.id eq id }.firstOrNull()
            if (existing == null) {
                MatchEvents.insert {
                    it[MatchEvents.id] = id
                    it[matchId] = UUID.fromString(data.str("matchId"))
                    it[type] = data.str("type")
                    it[playerId] = data.strOrNull("playerId")?.let { UUID.fromString(it) }
                    it[teamId] = UUID.fromString(data.str("teamId"))
                    it[minute] = data.str("minute").toInt()
                    it[extraData] = data.strOrNull("extraData") ?: "{}"
                    it[createdAt] = now
                    it[updatedAt] = now
                    it[syncVersion] = op.clientVersion + 1
                    it[lastModifiedAt] = now
                    it[isDeleted] = false
                }
            }
        }
    }

    // ── Row-to-JSON helpers ──

    private fun teamRowToJson(row: ResultRow): String = json.encodeToString(
        mapOf(
            "id" to row[Teams.id].toString(),
            "tenantId" to row[Teams.tenantId].toString(),
            "name" to row[Teams.name],
            "shortName" to (row[Teams.shortName] ?: ""),
            "logoUrl" to (row[Teams.logoUrl] ?: ""),
            "colors" to row[Teams.colors],
            "delegateId" to (row[Teams.delegateId]?.toString() ?: ""),
            "isActive" to row[Teams.isActive].toString(),
            "syncVersion" to row[Teams.syncVersion].toString(),
            "isDeleted" to row[Teams.isDeleted].toString()
        )
    )

    private fun playerRowToJson(row: ResultRow): String = json.encodeToString(
        mapOf(
            "id" to row[Players.id].toString(),
            "tenantId" to row[Players.tenantId].toString(),
            "teamId" to row[Players.teamId].toString(),
            "name" to row[Players.name],
            "jerseyNumber" to (row[Players.jerseyNumber]?.toString() ?: ""),
            "position" to row[Players.position],
            "isActive" to row[Players.isActive].toString(),
            "syncVersion" to row[Players.syncVersion].toString(),
            "isDeleted" to row[Players.isDeleted].toString()
        )
    )

    private fun tournamentRowToJson(row: ResultRow): String = json.encodeToString(
        mapOf(
            "id" to row[Tournaments.id].toString(),
            "tenantId" to row[Tournaments.tenantId].toString(),
            "name" to row[Tournaments.name],
            "format" to row[Tournaments.format],
            "status" to row[Tournaments.status],
            "syncVersion" to row[Tournaments.syncVersion].toString(),
            "isDeleted" to row[Tournaments.isDeleted].toString()
        )
    )

    private fun matchRowToJson(row: ResultRow): String = json.encodeToString(
        mapOf(
            "id" to row[Matches.id].toString(),
            "tenantId" to row[Matches.tenantId].toString(),
            "tournamentId" to row[Matches.tournamentId].toString(),
            "homeTeamId" to row[Matches.homeTeamId].toString(),
            "awayTeamId" to row[Matches.awayTeamId].toString(),
            "matchDate" to row[Matches.matchDate].toString(),
            "homeScore" to row[Matches.homeScore].toString(),
            "awayScore" to row[Matches.awayScore].toString(),
            "status" to row[Matches.status],
            "matchday" to (row[Matches.matchday]?.toString() ?: ""),
            "syncVersion" to row[Matches.syncVersion].toString(),
            "isDeleted" to row[Matches.isDeleted].toString()
        )
    )

    private fun matchEventRowToJson(row: ResultRow): String = json.encodeToString(
        mapOf(
            "id" to row[MatchEvents.id].toString(),
            "matchId" to row[MatchEvents.matchId].toString(),
            "type" to row[MatchEvents.type],
            "playerId" to (row[MatchEvents.playerId]?.toString() ?: ""),
            "teamId" to row[MatchEvents.teamId].toString(),
            "minute" to row[MatchEvents.minute].toString(),
            "extraData" to row[MatchEvents.extraData],
            "syncVersion" to row[MatchEvents.syncVersion].toString(),
            "isDeleted" to row[MatchEvents.isDeleted].toString()
        )
    )
}

@Serializable
data class SyncOperationData(
    val type: String,
    val id: String,
    val data: String,
    val clientVersion: Long
)

// JSON helper extensions
private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content ?: ""
private fun JsonObject.strOrNull(key: String): String? = this[key]?.jsonPrimitive?.content
