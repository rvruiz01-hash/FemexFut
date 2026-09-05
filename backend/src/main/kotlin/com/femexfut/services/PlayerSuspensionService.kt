package com.femexfut.services

import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

/**
 * Gestión de suspensiones de jugadores (V7 / Fase D-3).
 *
 * Modo "por fecha" (ends_at): se desactiva sola cuando hoy > ends_at — el
 * sweep es lazy en list().
 *
 * Modo "por partidos" (matches_count): cada vez que una cédula CLOSED se
 * cierra para un partido donde juega el equipo del jugador, decrementamos
 * matches_remaining. El pivot player_suspension_matches con UNIQUE(suspension,
 * match) evita doble conteo si la cédula se reabre y vuelve a cerrarse.
 */
class PlayerSuspensionService {

    // ── Reads ──

    fun list(
        ownerL1Id: UUID,
        activeOnly: Boolean = false,
        playerId: UUID? = null,
        teamId: UUID? = null
    ): List<PlayerSuspensionResponse> = transaction {
        sweepExpired(ownerL1Id)
        val rows = (PlayerSuspensions innerJoin Players innerJoin Teams)
            .selectAll()
            .where {
                var cond: Op<Boolean> =
                    (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
                    (PlayerSuspensions.isDeleted eq false) and
                    (Players.id eq PlayerSuspensions.playerId) and
                    (Teams.id eq Players.teamId)
                if (activeOnly) cond = cond and (PlayerSuspensions.isActive eq true)
                playerId?.let { cond = cond and (PlayerSuspensions.playerId eq it) }
                teamId?.let { cond = cond and (Players.teamId eq it) }
                cond
            }
            .orderBy(PlayerSuspensions.createdAt, SortOrder.DESC)
            .map { it.toResponse() }
        rows
    }

    fun getById(id: UUID, ownerL1Id: UUID): PlayerSuspensionResponse = transaction {
        (PlayerSuspensions innerJoin Players innerJoin Teams)
            .selectAll()
            .where {
                (PlayerSuspensions.id eq id) and
                (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
                (PlayerSuspensions.isDeleted eq false) and
                (Players.id eq PlayerSuspensions.playerId) and
                (Teams.id eq Players.teamId)
            }
            .firstOrNull()
            ?.toResponse() ?: throw NotFoundException("Suspensión no encontrada")
    }

    /**
     * Para un set de playerIds, devuelve sólo las suspensiones ACTIVAS por jugador.
     */
    fun getActiveSuspensionsForPlayers(
        playerIds: List<UUID>,
        ownerL1Id: UUID
    ): Map<String, List<PlayerSuspensionResponse>> = transaction {
        if (playerIds.isEmpty()) return@transaction emptyMap()
        sweepExpired(ownerL1Id)
        (PlayerSuspensions innerJoin Players innerJoin Teams)
            .selectAll()
            .where {
                (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
                (PlayerSuspensions.isDeleted eq false) and
                (PlayerSuspensions.isActive eq true) and
                (PlayerSuspensions.playerId inList playerIds) and
                (Players.id eq PlayerSuspensions.playerId) and
                (Teams.id eq Players.teamId)
            }
            .map { it.toResponse() }
            .groupBy { it.playerId }
    }

    fun isPlayerSuspended(playerId: UUID, ownerL1Id: UUID): Boolean = transaction {
        sweepExpired(ownerL1Id)
        PlayerSuspensions.selectAll().where {
            (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
            (PlayerSuspensions.playerId eq playerId) and
            (PlayerSuspensions.isActive eq true) and
            (PlayerSuspensions.isDeleted eq false)
        }.any()
    }

    // ── Writes ──

    fun create(
        request: CreatePlayerSuspensionRequest,
        actorId: UUID,
        ownerL1Id: UUID
    ): PlayerSuspensionResponse = transaction {
        val playerUuid = UUID.fromString(request.playerId)
        Players.selectAll().where {
            (Players.id eq playerUuid) and
            (Players.ownerL1Id eq ownerL1Id) and
            (Players.isDeleted eq false)
        }.firstOrNull() ?: throw NotFoundException("Jugador no encontrado")

        if (request.endsAt == null && request.matchesCount == null) {
            throw IllegalArgumentException("Indicá fecha de fin o cantidad de partidos")
        }
        if (request.matchesCount != null && request.matchesCount <= 0) {
            throw IllegalArgumentException("La cantidad de partidos debe ser mayor a 0")
        }
        val startsAt = LocalDate.parse(request.startsAt)
        val endsAt = request.endsAt?.let { LocalDate.parse(it) }
        if (endsAt != null && endsAt.isBefore(startsAt)) {
            throw IllegalArgumentException("La fecha de fin no puede ser anterior a la de inicio")
        }

        val now = OffsetDateTime.now()
        val newId = PlayerSuspensions.insert {
            it[PlayerSuspensions.ownerL1Id] = ownerL1Id
            it[PlayerSuspensions.playerId] = playerUuid
            it[reason] = request.reason
            it[PlayerSuspensions.startsAt] = startsAt
            it[PlayerSuspensions.endsAt] = endsAt
            it[matchesCount] = request.matchesCount
            it[matchesRemaining] = request.matchesCount
            it[isActive] = true
            it[createdAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[createdBy] = actorId
            it[lastModifiedBy] = actorId
        } get PlayerSuspensions.id

        getById(newId, ownerL1Id)
    }

    fun update(
        id: UUID,
        request: UpdatePlayerSuspensionRequest,
        actorId: UUID,
        ownerL1Id: UUID
    ): PlayerSuspensionResponse = transaction {
        val existing = PlayerSuspensions.selectAll().where {
            (PlayerSuspensions.id eq id) and
            (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
            (PlayerSuspensions.isDeleted eq false)
        }.firstOrNull() ?: throw NotFoundException("Suspensión no encontrada")

        if (request.endsAt == null && request.matchesCount == null) {
            throw IllegalArgumentException("Indicá fecha de fin o cantidad de partidos")
        }
        if (request.matchesCount != null && request.matchesCount <= 0) {
            throw IllegalArgumentException("La cantidad de partidos debe ser mayor a 0")
        }
        val startsAt = LocalDate.parse(request.startsAt)
        val endsAt = request.endsAt?.let { LocalDate.parse(it) }
        if (endsAt != null && endsAt.isBefore(startsAt)) {
            throw IllegalArgumentException("La fecha de fin no puede ser anterior a la de inicio")
        }
        if (request.matchesRemaining != null && request.matchesRemaining < 0) {
            throw IllegalArgumentException("Partidos restantes no puede ser negativo")
        }

        val now = OffsetDateTime.now()
        PlayerSuspensions.update({ PlayerSuspensions.id eq id }) {
            it[reason] = request.reason
            it[PlayerSuspensions.startsAt] = startsAt
            it[PlayerSuspensions.endsAt] = endsAt
            it[matchesCount] = request.matchesCount
            it[matchesRemaining] = request.matchesRemaining ?: request.matchesCount
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = existing[PlayerSuspensions.syncVersion] + 1L
        }
        getById(id, ownerL1Id)
    }

    fun cancel(id: UUID, actorId: UUID, ownerL1Id: UUID): Unit = transaction {
        val existing = PlayerSuspensions.selectAll().where {
            (PlayerSuspensions.id eq id) and
            (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
            (PlayerSuspensions.isDeleted eq false)
        }.firstOrNull() ?: throw NotFoundException("Suspensión no encontrada")

        val now = OffsetDateTime.now()
        PlayerSuspensions.update({ PlayerSuspensions.id eq id }) {
            it[isActive] = false
            it[deactivatedAt] = now
            it[deactivationReason] = "CANCELLED"
            it[isDeleted] = true
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = existing[PlayerSuspensions.syncVersion] + 1L
        }
    }

    // ── Hook desde RefereeSheetService.close() ──

    /**
     * Aplica el partido a las suspensiones activas con `matches_remaining > 0`
     * de los jugadores de los equipos involucrados. Idempotente vía pivot.
     */
    fun applyMatchToSuspensions(matchId: UUID, ownerL1Id: UUID): Unit = transaction {
        val matchRow = Matches.selectAll().where {
            (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id)
        }.firstOrNull() ?: return@transaction
        val homeTeamId = matchRow[Matches.homeTeamId]
        val awayTeamId = matchRow[Matches.awayTeamId]

        // Suspensiones activas modo "partidos" cuyos jugadores son de uno de los teams del match.
        val candidates = (PlayerSuspensions innerJoin Players)
            .select(PlayerSuspensions.id, PlayerSuspensions.matchesRemaining, PlayerSuspensions.syncVersion)
            .where {
                (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
                (PlayerSuspensions.isDeleted eq false) and
                (PlayerSuspensions.isActive eq true) and
                (PlayerSuspensions.matchesRemaining greater 0) and
                (Players.id eq PlayerSuspensions.playerId) and
                ((Players.teamId eq homeTeamId) or (Players.teamId eq awayTeamId))
            }
            .map { Triple(it[PlayerSuspensions.id], it[PlayerSuspensions.matchesRemaining], it[PlayerSuspensions.syncVersion]) }

        val now = OffsetDateTime.now()
        for ((suspId, remaining, version) in candidates) {
            // Idempotencia: si ya está aplicado a este match, no decrementar.
            val alreadyApplied = PlayerSuspensionMatches.selectAll().where {
                (PlayerSuspensionMatches.suspensionId eq suspId) and
                (PlayerSuspensionMatches.matchId eq matchId)
            }.any()
            if (alreadyApplied) continue

            PlayerSuspensionMatches.insert {
                it[suspensionId] = suspId
                it[PlayerSuspensionMatches.matchId] = matchId
                it[appliedAt] = now
            }
            val newRemaining = (remaining ?: 0) - 1
            PlayerSuspensions.update({ PlayerSuspensions.id eq suspId }) {
                it[matchesRemaining] = newRemaining
                it[updatedAt] = now
                it[lastModifiedAt] = now
                it[syncVersion] = version + 1L
                if (newRemaining <= 0) {
                    it[isActive] = false
                    it[deactivatedAt] = now
                    it[deactivationReason] = "MATCHES_COMPLETED"
                }
            }
        }
    }

    // ── Sweep lazy de expiradas (modo fecha) ──

    private fun sweepExpired(ownerL1Id: UUID) {
        val today = LocalDate.now()
        val now = OffsetDateTime.now()
        PlayerSuspensions.update({
            (PlayerSuspensions.ownerL1Id eq ownerL1Id) and
            (PlayerSuspensions.isActive eq true) and
            (PlayerSuspensions.endsAt.isNotNull()) and
            (PlayerSuspensions.endsAt less today)
        }) {
            it[isActive] = false
            it[deactivatedAt] = now
            it[deactivationReason] = "EXPIRED"
            it[updatedAt] = now
            it[lastModifiedAt] = now
        }
    }

    // ── Mapping ──

    private fun ResultRow.toResponse(): PlayerSuspensionResponse = PlayerSuspensionResponse(
        id = this[PlayerSuspensions.id].toString(),
        playerId = this[PlayerSuspensions.playerId].toString(),
        playerName = this[Players.name],
        teamId = this[Players.teamId].toString(),
        teamName = this[Teams.name],
        reason = this[PlayerSuspensions.reason],
        startsAt = this[PlayerSuspensions.startsAt].toString(),
        endsAt = this[PlayerSuspensions.endsAt]?.toString(),
        matchesCount = this[PlayerSuspensions.matchesCount],
        matchesRemaining = this[PlayerSuspensions.matchesRemaining],
        isActive = this[PlayerSuspensions.isActive],
        deactivatedAt = this[PlayerSuspensions.deactivatedAt]?.toString(),
        deactivationReason = this[PlayerSuspensions.deactivationReason],
        createdAt = this[PlayerSuspensions.createdAt].toString(),
        createdBy = this[PlayerSuspensions.createdBy]?.toString(),
        syncVersion = this[PlayerSuspensions.syncVersion]
    )
}
