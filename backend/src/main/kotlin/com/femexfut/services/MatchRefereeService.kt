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
 * Asignación de árbitros a partidos. Hasta 3 árbitros por partido:
 * CENTRAL + ASSISTANT_1 + ASSISTANT_2. Cada slot puede ser un user con
 * role=ARBITRO o un nombre libre sin login.
 */
class MatchRefereeService {

    private val validRoles = setOf("CENTRAL", "ASSISTANT_1", "ASSISTANT_2")

    /**
     * Lista los árbitros asignados a un partido. Valida que el partido
     * pertenezca al ownerL1Id del caller.
     */
    fun list(matchId: UUID, ownerL1Id: UUID): List<MatchRefereeResponse> = transaction {
        // Validar que el partido es del tenant correcto
        Matches.selectAll()
            .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) }
            .firstOrNull() ?: throw NotFoundException("Partido no encontrado")

        MatchReferees
            .leftJoin(Users, { MatchReferees.userId }, { Users.id })
            .selectAll()
            .where { MatchReferees.matchId eq matchId }
            .map { row ->
                val storedName = row.getOrNull(MatchReferees.name)
                val userName = row.getOrNull(MatchReferees.userId)?.let { row.getOrNull(Users.name) }
                val storedLicense = row.getOrNull(MatchReferees.licenseNumber)
                val userLicense = row.getOrNull(MatchReferees.userId)?.let { row.getOrNull(Users.licenseNumber) }

                MatchRefereeResponse(
                    id = row[MatchReferees.id].toString(),
                    matchId = row[MatchReferees.matchId].toString(),
                    role = row[MatchReferees.role],
                    userId = row.getOrNull(MatchReferees.userId)?.toString(),
                    // Display: nombre stored, si no, el del user joined
                    name = storedName ?: userName ?: "(sin nombre)",
                    licenseNumber = storedLicense ?: userLicense,
                    assignedAt = row[MatchReferees.assignedAt].toString(),
                    assignedBy = row.getOrNull(MatchReferees.assignedBy)?.toString()
                )
            }
    }

    /**
     * Reemplaza COMPLETAMENTE las asignaciones de árbitros del partido.
     * Borra todas las existentes e inserta las nuevas en una transacción.
     */
    fun setAll(
        matchId: UUID,
        request: SetMatchRefereesRequest,
        ownerL1Id: UUID,
        assignedBy: UUID
    ): List<MatchRefereeResponse> = transaction {
        // Validar partido
        Matches.selectAll()
            .where { (Matches.id eq matchId) and (Matches.ownerL1Id eq ownerL1Id) and (Matches.isDeleted eq false) }
            .firstOrNull() ?: throw NotFoundException("Partido no encontrado")

        // Validar requests
        val seenRoles = mutableSetOf<String>()
        for (r in request.referees) {
            if (r.role !in validRoles) {
                throw IllegalArgumentException("Rol inválido: ${r.role}")
            }
            if (!seenRoles.add(r.role)) {
                throw IllegalArgumentException("Rol duplicado: ${r.role}")
            }
            if (r.userId.isNullOrBlank() && r.name.isNullOrBlank()) {
                throw IllegalArgumentException("Cada árbitro debe tener userId o name")
            }
            // Si es user registrado, validar que sea ARBITRO del mismo tenant
            if (!r.userId.isNullOrBlank()) {
                val user = Users.selectAll()
                    .where { (Users.id eq UUID.fromString(r.userId)) and (Users.isDeleted eq false) }
                    .firstOrNull() ?: throw NotFoundException("Usuario árbitro no encontrado")
                if (user[Users.ownerL1Id] != ownerL1Id) {
                    throw AuthorizationException("No se puede asignar un árbitro de otra organización")
                }
                if (user[Users.role] != "ARBITRO") {
                    throw AuthorizationException("El usuario no tiene rol ARBITRO")
                }
                if (!user[Users.isActive]) {
                    throw AuthorizationException("El árbitro está inhabilitado")
                }
            }
        }

        // Borrar todas las existentes
        MatchReferees.deleteWhere { MatchReferees.matchId eq matchId }

        // Insertar nuevas
        val now = OffsetDateTime.now()
        for (r in request.referees) {
            MatchReferees.insert {
                it[MatchReferees.matchId] = matchId
                it[role] = r.role
                it[userId] = r.userId?.takeIf { s -> s.isNotBlank() }?.let { s -> UUID.fromString(s) }
                it[name] = r.name?.takeIf { s -> s.isNotBlank() }
                it[licenseNumber] = r.licenseNumber?.takeIf { s -> s.isNotBlank() }
                it[assignedAt] = now
                it[MatchReferees.assignedBy] = assignedBy
            }
        }

        // Devolver lista fresca via list() — re-uses join lookup
        list(matchId, ownerL1Id)
    }
}
