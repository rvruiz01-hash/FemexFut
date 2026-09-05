package com.femexfut.services

import com.femexfut.config.AuthorizationException
import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

/**
 * Alineaciones por (match, team).
 *
 * El DT del equipo carga la titular antes del partido. Si el DT no la cargó,
 * el ÁRBITRO asignado al partido también puede llenarla. Audit completo via
 * submittedBy + lastModifiedBy.
 *
 * Validaciones estrictas SOLO al pasar a status=CONFIRMED. En DRAFT permitimos
 * guardar parcial para que el DT pueda venir y completarla en varias sesiones.
 */
class MatchLineupService(
    private val suspensionService: PlayerSuspensionService = PlayerSuspensionService()
) {

    /**
     * Lista las alineaciones (ambos equipos) de un partido.
     */
    fun list(matchId: UUID, ownerL1Id: UUID): List<MatchLineupResponse> = transaction {
        validateMatch(matchId, ownerL1Id)
        MatchLineups.selectAll()
            .where { MatchLineups.matchId eq matchId }
            .map { it.toResponse(loadChildren = true) }
    }

    /**
     * Devuelve la alineación de un team para el match. Si no existe, devuelve
     * un DRAFT vacío en memoria (NO lo persiste). Esto facilita el flow del
     * cliente: pedir GET y siempre recibir un objeto editable.
     */
    fun getOrEmpty(matchId: UUID, teamId: UUID, ownerL1Id: UUID): MatchLineupResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        validateTeamInMatch(matchId, teamId)

        val existing = MatchLineups.selectAll()
            .where { (MatchLineups.matchId eq matchId) and (MatchLineups.teamId eq teamId) }
            .firstOrNull()

        if (existing != null) {
            existing.toResponse(loadChildren = true)
        } else {
            // DRAFT vacío sintético — no insertado
            MatchLineupResponse(
                id = "",
                matchId = matchId.toString(),
                teamId = teamId.toString(),
                status = "DRAFT",
                captainPlayerId = null,
                goalkeeperPlayerId = null,
                players = emptyList(),
                staff = emptyList()
            )
        }
    }

    /**
     * Upsert de la alineación. Reemplaza totalmente players + staff dentro de
     * una transacción.
     *
     * Si status=CONFIRMED, valida estrictamente todas las reglas. Si DRAFT,
     * permite guardar parcial.
     */
    fun save(
        matchId: UUID,
        teamId: UUID,
        request: MatchLineupRequest,
        actorId: UUID,
        actorRole: String,
        ownerL1Id: UUID
    ): MatchLineupResponse = transaction {
        validateMatch(matchId, ownerL1Id)
        validateTeamInMatch(matchId, teamId)

        if (request.status !in setOf("DRAFT", "CONFIRMED")) {
            throw IllegalArgumentException("Validación: status inválido (${request.status})")
        }

        // Permiso: full admin / DT del team / árbitro asignado al partido
        if (!canEditLineup(matchId, teamId, actorId, actorRole)) {
            throw AuthorizationException("No autorizado a editar la alineación de este equipo")
        }

        // Cargar match para reglas
        val matchRow = Matches.selectAll().where { Matches.id eq matchId }.first()
        val startersExpected = matchRow[Matches.startersPerTeam]   // null = libre
        val subsExpected = matchRow[Matches.substitutesCount]       // null = libre
        val requiresBackupGk = matchRow[Matches.requiresBackupGoalkeeper]
        val minStaff = matchRow[Matches.minStaffCount]

        // Validar players: pertenezcan al team y no haya duplicados
        val playerIds = request.players.map { UUID.fromString(it.playerId) }
        if (playerIds.toSet().size != playerIds.size) {
            throw IllegalArgumentException("Validación: hay jugadores duplicados")
        }
        if (playerIds.isNotEmpty()) {
            val belonging = Players.selectAll().where {
                (Players.id inList playerIds) and (Players.teamId eq teamId) and (Players.isDeleted eq false)
            }.count()
            if (belonging.toInt() != playerIds.size) {
                throw IllegalArgumentException("Validación: hay jugadores que no pertenecen al equipo")
            }
        }
        // D-3: bloquear jugadores suspendidos (cualquier rol — starter o sub).
        if (playerIds.isNotEmpty()) {
            val activeByPlayer = suspensionService.getActiveSuspensionsForPlayers(playerIds, ownerL1Id)
            if (activeByPlayer.isNotEmpty()) {
                val nameById = Players.selectAll().where { Players.id inList activeByPlayer.keys.map { UUID.fromString(it) } }
                    .associate { it[Players.id].toString() to it[Players.name] }
                val firstId = activeByPlayer.keys.first()
                val name = nameById[firstId] ?: firstId
                throw IllegalArgumentException("Jugador suspendido: $name — no puede ser incluido en la alineación")
            }
        }

        for (e in request.players) {
            if (e.role !in setOf("STARTER", "SUBSTITUTE")) {
                throw IllegalArgumentException("Validación: rol de player inválido (${e.role})")
            }
            if (e.isBackupGoalkeeper && e.role != "SUBSTITUTE") {
                throw IllegalArgumentException("Validación: backup goalkeeper sólo aplica a SUBSTITUTE")
            }
        }

        // Validar staff: pertenezcan al team
        val staffIds = request.staff.map { UUID.fromString(it.teamStaffId) }
        if (staffIds.toSet().size != staffIds.size) {
            throw IllegalArgumentException("Validación: hay staff duplicado")
        }
        if (staffIds.isNotEmpty()) {
            val belonging = TeamStaff.selectAll().where {
                (TeamStaff.id inList staffIds) and (TeamStaff.teamId eq teamId) and (TeamStaff.isDeleted eq false)
            }.count()
            if (belonging.toInt() != staffIds.size) {
                throw IllegalArgumentException("Validación: hay staff que no pertenece al equipo")
            }
        }

        // Lookup de posiciones para validaciones GK
        val playerPositions: Map<UUID, String> = if (playerIds.isEmpty()) emptyMap() else
            Players.selectAll().where { Players.id inList playerIds }
                .associate { it[Players.id] to it[Players.position] }

        val starters = request.players.filter { it.role == "STARTER" }
        val substitutes = request.players.filter { it.role == "SUBSTITUTE" }

        val captainUuid = request.captainPlayerId?.let { UUID.fromString(it) }
        val goalkeeperUuid = request.goalkeeperPlayerId?.let { UUID.fromString(it) }

        // ── Validaciones estrictas SOLO si CONFIRMED ──
        if (request.status == "CONFIRMED") {
            // starters count
            if (startersExpected != null && starters.size != startersExpected) {
                throw IllegalArgumentException("Validación: se requieren $startersExpected titulares (recibidos ${starters.size})")
            }
            if (startersExpected == null && starters.isEmpty()) {
                throw IllegalArgumentException("Validación: se requiere al menos un titular")
            }
            // subs count
            val subsRequired = subsExpected ?: 0
            if (subsExpected != null && substitutes.size != subsRequired) {
                throw IllegalArgumentException("Validación: se requieren $subsRequired suplentes (recibidos ${substitutes.size})")
            }
            // captain in starters
            if (captainUuid == null) {
                throw IllegalArgumentException("Validación: capitán requerido")
            }
            if (starters.none { UUID.fromString(it.playerId) == captainUuid }) {
                throw IllegalArgumentException("Validación: el capitán debe ser titular")
            }
            // goalkeeper: si hay un titular con position=GK, no es necesario
            // designarlo. Si no hay ninguno, debe venir goalkeeperPlayerId
            // y debe ser titular.
            val starterIds = starters.map { UUID.fromString(it.playerId) }
            val gkInStarters = starterIds.any { playerPositions[it] == "GK" }
            if (!gkInStarters) {
                if (goalkeeperUuid == null) {
                    throw IllegalArgumentException("Validación: ningún titular es portero — designar goalkeeperPlayerId")
                }
                if (goalkeeperUuid !in starterIds) {
                    throw IllegalArgumentException("Validación: el portero designado debe ser titular")
                }
            }
            // backup goalkeeper si requerido
            if (requiresBackupGk) {
                val subIds = substitutes.map { UUID.fromString(it.playerId) }
                val hasBackup = substitutes.any { it.isBackupGoalkeeper } ||
                    subIds.any { playerPositions[it] == "GK" }
                if (!hasBackup) {
                    throw IllegalArgumentException("Validación: el partido requiere portero suplente (GK en suplentes o marcado como backup)")
                }
            }
            // staff count
            if (request.staff.size < minStaff) {
                throw IllegalArgumentException("Validación: se requiere mínimo $minStaff miembros del cuerpo técnico (recibidos ${request.staff.size})")
            }
        }

        // ── Upsert ──
        val now = OffsetDateTime.now()
        val existing = MatchLineups.selectAll()
            .where { (MatchLineups.matchId eq matchId) and (MatchLineups.teamId eq teamId) }
            .firstOrNull()

        val lineupId: UUID = if (existing == null) {
            MatchLineups.insert {
                it[MatchLineups.matchId] = matchId
                it[MatchLineups.teamId] = teamId
                it[status] = request.status
                it[captainPlayerId] = captainUuid
                it[goalkeeperPlayerId] = goalkeeperUuid
                it[submittedBy] = actorId
                it[submittedAt] = now
                it[createdAt] = now
                it[updatedAt] = now
                it[lastModifiedAt] = now
                it[createdBy] = actorId
                it[lastModifiedBy] = actorId
            } get MatchLineups.id
        } else {
            val id = existing[MatchLineups.id]
            val newVersion = existing[MatchLineups.syncVersion] + 1L
            MatchLineups.update({ MatchLineups.id eq id }) {
                it[status] = request.status
                it[captainPlayerId] = captainUuid
                it[goalkeeperPlayerId] = goalkeeperUuid
                it[submittedBy] = actorId
                it[submittedAt] = now
                it[updatedAt] = now
                it[lastModifiedAt] = now
                it[lastModifiedBy] = actorId
                it[syncVersion] = newVersion
            }
            // Reemplazar children
            MatchLineupPlayers.deleteWhere { MatchLineupPlayers.matchLineupId eq id }
            MatchLineupStaff.deleteWhere { MatchLineupStaff.matchLineupId eq id }
            id
        }

        // Insertar players + staff frescos
        for (e in request.players) {
            MatchLineupPlayers.insert {
                it[matchLineupId] = lineupId
                it[playerId] = UUID.fromString(e.playerId)
                it[role] = e.role
                it[isBackupGoalkeeper] = e.isBackupGoalkeeper
                it[createdAt] = now
                it[createdBy] = actorId
            }
        }
        for (s in request.staff) {
            MatchLineupStaff.insert {
                it[matchLineupId] = lineupId
                it[teamStaffId] = UUID.fromString(s.teamStaffId)
                it[createdAt] = now
                it[createdBy] = actorId
            }
        }

        MatchLineups.selectAll().where { MatchLineups.id eq lineupId }.first().toResponse(loadChildren = true)
    }

    /**
     * Permiso para editar la alineación de un team en un match.
     */
    fun canEditLineup(matchId: UUID, teamId: UUID, actorId: UUID, actorRole: String): Boolean {
        if (actorRole == "ADMIN_L1" || actorRole == "ADMIN_L2" || actorRole == "SUPER_ADMIN") return true
        return transaction {
            when (actorRole) {
                "DT" -> DtTeams.selectAll().where {
                    (DtTeams.userId eq actorId) and (DtTeams.teamId eq teamId)
                }.any()
                "ARBITRO" -> MatchReferees.selectAll().where {
                    (MatchReferees.matchId eq matchId) and (MatchReferees.userId eq actorId)
                }.any()
                else -> false
            }
        }
    }

    // ── Helpers ──

    private fun validateMatch(matchId: UUID, ownerL1Id: UUID) {
        Matches.selectAll()
            .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) }
            .firstOrNull() ?: throw NotFoundException("Partido no encontrado")
    }

    private fun validateTeamInMatch(matchId: UUID, teamId: UUID) {
        val row = Matches.selectAll().where { Matches.id eq matchId }.first()
        if (row[Matches.homeTeamId] != teamId && row[Matches.awayTeamId] != teamId) {
            throw IllegalArgumentException("El equipo no participa en este partido")
        }
    }

    private fun ResultRow.toResponse(loadChildren: Boolean): MatchLineupResponse {
        val id = this[MatchLineups.id]
        val children: Pair<List<LineupPlayerEntry>, List<LineupStaffEntry>> = if (loadChildren) {
            val players = MatchLineupPlayers.selectAll()
                .where { MatchLineupPlayers.matchLineupId eq id }
                .map {
                    LineupPlayerEntry(
                        playerId = it[MatchLineupPlayers.playerId].toString(),
                        role = it[MatchLineupPlayers.role],
                        isBackupGoalkeeper = it[MatchLineupPlayers.isBackupGoalkeeper]
                    )
                }
            val staff = MatchLineupStaff.selectAll()
                .where { MatchLineupStaff.matchLineupId eq id }
                .map { LineupStaffEntry(teamStaffId = it[MatchLineupStaff.teamStaffId].toString()) }
            players to staff
        } else emptyList<LineupPlayerEntry>() to emptyList()

        return MatchLineupResponse(
            id = id.toString(),
            matchId = this[MatchLineups.matchId].toString(),
            teamId = this[MatchLineups.teamId].toString(),
            status = this[MatchLineups.status],
            captainPlayerId = this[MatchLineups.captainPlayerId]?.toString(),
            goalkeeperPlayerId = this[MatchLineups.goalkeeperPlayerId]?.toString(),
            players = children.first,
            staff = children.second,
            submittedBy = this[MatchLineups.submittedBy]?.toString(),
            submittedAt = this[MatchLineups.submittedAt]?.toString(),
            lastModifiedBy = this[MatchLineups.lastModifiedBy]?.toString(),
            lastModifiedAt = this[MatchLineups.lastModifiedAt].toString(),
            syncVersion = this[MatchLineups.syncVersion]
        )
    }
}
