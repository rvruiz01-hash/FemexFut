package com.femexfut.services

import com.femexfut.config.AuthorizationException
import com.femexfut.config.NotFoundException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

/**
 * CRUD del cuerpo técnico de un equipo. Pueden haber múltiples filas con el
 * mismo role (varios médicos, varios utileros, etc.).
 *
 * Permisos para mutaciones: DT del team o full admin del tenant — el route
 * lo aplica via [com.femexfut.middleware.requireDtOrFullAdmin].
 */
class TeamStaffService {

    private val validRoles = setOf(
        "DIRECTOR_TECNICO", "AUXILIAR_TECNICO", "PREPARADOR_FISICO",
        "ENTRENADOR_PORTEROS", "MEDICO", "FISIOTERAPEUTA", "DELEGADO", "UTILERO"
    )

    fun list(teamId: UUID, ownerL1Id: UUID): List<TeamStaffResponse> = transaction {
        // Validar que el team pertenezca al tenant
        Teams.selectAll()
            .where { (Teams.id eq teamId) and (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
            .firstOrNull() ?: throw NotFoundException("Equipo no encontrado")

        TeamStaff.selectAll()
            .where {
                (TeamStaff.teamId eq teamId) and
                (TeamStaff.ownerL1Id eq ownerL1Id) and
                (TeamStaff.isDeleted eq false)
            }
            .map { it.toResponse() }
    }

    fun create(
        teamId: UUID,
        request: TeamStaffRequest,
        ownerL1Id: UUID,
        actorId: UUID
    ): TeamStaffResponse = transaction {
        validateRole(request.role)
        // Validar team del tenant
        Teams.selectAll()
            .where { (Teams.id eq teamId) and (Teams.ownerL1Id eq ownerL1Id) and (Teams.isDeleted eq false) }
            .firstOrNull() ?: throw NotFoundException("Equipo no encontrado")

        val now = OffsetDateTime.now()
        val newId = TeamStaff.insert {
            it[TeamStaff.ownerL1Id] = ownerL1Id
            it[TeamStaff.teamId] = teamId
            it[name] = request.name
            it[role] = request.role
            it[photoUrl] = request.photoUrl
            it[createdAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[createdBy] = actorId
            it[lastModifiedBy] = actorId
        } get TeamStaff.id

        TeamStaff.selectAll().where { TeamStaff.id eq newId }.first().toResponse()
    }

    fun update(
        teamId: UUID,
        staffId: UUID,
        request: TeamStaffRequest,
        ownerL1Id: UUID,
        actorId: UUID
    ): TeamStaffResponse = transaction {
        validateRole(request.role)
        val existing = TeamStaff.selectAll()
            .where {
                (TeamStaff.id eq staffId) and
                (TeamStaff.teamId eq teamId) and
                (TeamStaff.ownerL1Id eq ownerL1Id) and
                (TeamStaff.isDeleted eq false)
            }
            .firstOrNull() ?: throw NotFoundException("Staff no encontrado")

        val now = OffsetDateTime.now()
        val newVersion = existing[TeamStaff.syncVersion] + 1L
        TeamStaff.update({ TeamStaff.id eq staffId }) {
            it[name] = request.name
            it[role] = request.role
            it[photoUrl] = request.photoUrl
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = newVersion
        }
        TeamStaff.selectAll().where { TeamStaff.id eq staffId }.first().toResponse()
    }

    fun delete(teamId: UUID, staffId: UUID, ownerL1Id: UUID): Unit = transaction {
        val now = OffsetDateTime.now()
        val updated = TeamStaff.update({
            (TeamStaff.id eq staffId) and
            (TeamStaff.teamId eq teamId) and
            (TeamStaff.ownerL1Id eq ownerL1Id)
        }) {
            it[isDeleted] = true
            it[updatedAt] = now
            it[lastModifiedAt] = now
        }
        if (updated == 0) throw NotFoundException("Staff no encontrado")
    }

    private fun validateRole(role: String) {
        if (role !in validRoles) {
            throw IllegalArgumentException("Rol de staff inválido: $role")
        }
    }

    private fun ResultRow.toResponse(): TeamStaffResponse = TeamStaffResponse(
        id = this[TeamStaff.id].toString(),
        ownerL1Id = this[TeamStaff.ownerL1Id].toString(),
        teamId = this[TeamStaff.teamId].toString(),
        name = this[TeamStaff.name],
        role = this[TeamStaff.role],
        photoUrl = this[TeamStaff.photoUrl],
        isActive = this[TeamStaff.isActive],
        syncVersion = this[TeamStaff.syncVersion]
    )
}
