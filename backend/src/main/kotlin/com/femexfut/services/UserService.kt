package com.femexfut.services

import at.favre.lib.crypto.bcrypt.BCrypt
import com.femexfut.config.AuthorizationException
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

/**
 * Gestiona usuarios de un tenant L1: ADMIN_L2, DT, ARBITRO, VISOR.
 *
 * Reglas de autorización (enforced acá, no en routes):
 *   ADMIN_L1 → puede crear/editar/eliminar L2, DT, ARBITRO, VISOR
 *   ADMIN_L2 → puede crear/editar/eliminar DT, ARBITRO, VISOR (no L2)
 *
 * Convenciones:
 *   - email único global
 *   - licenseNumber sólo se persiste cuando role=ARBITRO
 *   - VISORs pueden tener torneos asignados via pivot visor_tournaments
 *   - delete = soft delete (isDeleted=true)
 */
class UserService {

    private val managedRoles = setOf("ADMIN_L2", "DT", "ARBITRO", "VISOR")

    fun list(ownerL1Id: UUID): List<ManagedUserResponse> = transaction {
        val users = Users.selectAll()
            .where {
                (Users.ownerL1Id eq ownerL1Id) and
                    (Users.role inList managedRoles) and
                    (Users.isDeleted eq false)
            }
            .orderBy(Users.createdAt, SortOrder.DESC)
            .toList()

        users.map { row ->
            val role = row[Users.role]
            val tournamentIds = if (role == "VISOR") {
                VisorTournaments.selectAll()
                    .where { VisorTournaments.userId eq row[Users.id] }
                    .map { it[VisorTournaments.tournamentId].toString() }
            } else emptyList()
            row.toManagedUserResponse(tournamentIds)
        }
    }

    fun create(
        request: CreateUserRequest,
        creatorRole: String,
        creatorId: UUID,
        ownerL1Id: UUID
    ): ManagedUserResponse = transaction {
        if (request.role !in managedRoles) {
            throw IllegalArgumentException("Rol inválido: '${request.role}'. Permitidos: $managedRoles")
        }
        if (creatorRole == "ADMIN_L2" && request.role == "ADMIN_L2") {
            throw AuthorizationException("ADMIN_L2 no puede crear otros ADMIN_L2")
        }

        // Email único global
        val existingEmail = Users.selectAll().where { Users.email eq request.email }.firstOrNull()
        if (existingEmail != null) {
            throw IllegalArgumentException("El email '${request.email}' ya está registrado")
        }

        val newUserId = UUID.randomUUID()
        val now = OffsetDateTime.now()
        val newPasswordHash = BCrypt.withDefaults().hashToString(12, request.password.toCharArray())
        val effectiveLicense = if (request.role == "ARBITRO") request.licenseNumber else null

        Users.insert {
            it[id] = newUserId
            it[email] = request.email
            it[passwordHash] = newPasswordHash
            it[name] = request.name
            it[role] = request.role
            it[parentUserId] = creatorId
            it[Users.ownerL1Id] = ownerL1Id
            it[isActive] = true
            it[licenseNumber] = effectiveLicense
            it[createdAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[createdBy] = creatorId
            it[lastModifiedBy] = creatorId
        }

        // VISOR: asignar torneos si vinieron en el request
        var assignedTournamentIds: List<String> = emptyList()
        if (request.role == "VISOR" && request.tournamentIds.isNotEmpty()) {
            // Validar que todos pertenezcan al ownerL1Id
            val tournamentUUIDs = request.tournamentIds.map { UUID.fromString(it) }
            val validIds = Tournaments.selectAll()
                .where {
                    (Tournaments.id inList tournamentUUIDs) and
                        (Tournaments.ownerL1Id eq ownerL1Id) and
                        (Tournaments.isDeleted eq false)
                }
                .map { it[Tournaments.id] }

            if (validIds.size != tournamentUUIDs.size) {
                throw AuthorizationException("Algunos torneos no pertenecen a esta organización")
            }

            validIds.forEach { tId ->
                VisorTournaments.insert {
                    it[userId] = newUserId
                    it[tournamentId] = tId
                    it[assignedAt] = now
                    it[assignedBy] = creatorId
                }
            }
            assignedTournamentIds = validIds.map { it.toString() }
        }

        Users.selectAll().where { Users.id eq newUserId }.first().toManagedUserResponse(assignedTournamentIds)
    }

    fun update(
        id: UUID,
        request: UpdateUserRequest,
        actorRole: String,
        actorId: UUID,
        ownerL1Id: UUID
    ): ManagedUserResponse = transaction {
        val target = loadTargetInScope(id, ownerL1Id)
        val targetRole = target[Users.role]

        if (actorRole == "ADMIN_L2" && targetRole == "ADMIN_L2") {
            throw AuthorizationException("ADMIN_L2 no puede editar a otros ADMIN_L2")
        }

        // Email único global (si cambió)
        if (request.email != target[Users.email]) {
            val emailTaken = Users.selectAll()
                .where { (Users.email eq request.email) and (Users.id neq id) }
                .firstOrNull()
            if (emailTaken != null) {
                throw IllegalArgumentException("El email '${request.email}' ya está registrado")
            }
        }

        val now = OffsetDateTime.now()
        val newHash = request.password?.takeIf { it.isNotBlank() }
            ?.let { BCrypt.withDefaults().hashToString(12, it.toCharArray()) }
        val effectiveLicense = if (targetRole == "ARBITRO") request.licenseNumber else null

        Users.update({ Users.id eq id }) {
            it[name] = request.name
            it[email] = request.email
            it[licenseNumber] = effectiveLicense
            if (newHash != null) it[passwordHash] = newHash
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
            it[syncVersion] = Users.syncVersion + 1L
        }

        val tournamentIds = if (targetRole == "VISOR") {
            VisorTournaments.selectAll().where { VisorTournaments.userId eq id }
                .map { it[VisorTournaments.tournamentId].toString() }
        } else emptyList()

        Users.selectAll().where { Users.id eq id }.first().toManagedUserResponse(tournamentIds)
    }

    fun toggleActive(
        id: UUID,
        actorRole: String,
        actorId: UUID,
        ownerL1Id: UUID
    ): ManagedUserResponse = transaction {
        val target = loadTargetInScope(id, ownerL1Id)
        val targetRole = target[Users.role]

        if (actorRole == "ADMIN_L2" && targetRole == "ADMIN_L2") {
            throw AuthorizationException("ADMIN_L2 no puede modificar a otros ADMIN_L2")
        }

        val newState = !target[Users.isActive]
        val now = OffsetDateTime.now()

        Users.update({ Users.id eq id }) {
            it[isActive] = newState
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
        }

        val tournamentIds = if (targetRole == "VISOR") {
            VisorTournaments.selectAll().where { VisorTournaments.userId eq id }
                .map { it[VisorTournaments.tournamentId].toString() }
        } else emptyList()

        Users.selectAll().where { Users.id eq id }.first().toManagedUserResponse(tournamentIds)
    }

    fun delete(id: UUID, actorRole: String, actorId: UUID, ownerL1Id: UUID) = transaction {
        val target = loadTargetInScope(id, ownerL1Id)
        val targetRole = target[Users.role]

        if (actorRole == "ADMIN_L2" && targetRole == "ADMIN_L2") {
            throw AuthorizationException("ADMIN_L2 no puede eliminar a otros ADMIN_L2")
        }

        val now = OffsetDateTime.now()
        Users.update({ Users.id eq id }) {
            it[isDeleted] = true
            it[isActive] = false
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
        }
    }

    fun assignTournamentsToVisor(
        visorId: UUID,
        tournamentIds: List<String>,
        actorId: UUID,
        ownerL1Id: UUID
    ): ManagedUserResponse = transaction {
        val target = loadTargetInScope(visorId, ownerL1Id)
        if (target[Users.role] != "VISOR") {
            throw IllegalArgumentException("El usuario destino no es un VISOR")
        }

        val tournamentUUIDs = tournamentIds.map { UUID.fromString(it) }
        if (tournamentUUIDs.isNotEmpty()) {
            val validIds = Tournaments.selectAll()
                .where {
                    (Tournaments.id inList tournamentUUIDs) and
                        (Tournaments.ownerL1Id eq ownerL1Id) and
                        (Tournaments.isDeleted eq false)
                }
                .map { it[Tournaments.id] }
            if (validIds.size != tournamentUUIDs.size) {
                throw AuthorizationException("Algunos torneos no pertenecen a esta organización")
            }
        }

        // Reemplazo total
        exec("DELETE FROM visor_tournaments WHERE user_id = '$visorId'")
        val now = OffsetDateTime.now()
        val nowAssign = now
        val theVisorId = visorId
        val theActorId = actorId
        tournamentUUIDs.forEach { tId ->
            VisorTournaments.insert {
                it[userId] = theVisorId
                it[tournamentId] = tId
                it[assignedAt] = nowAssign
                it[assignedBy] = theActorId
            }
        }

        val finalIds = VisorTournaments.selectAll()
            .where { VisorTournaments.userId eq visorId }
            .map { it[VisorTournaments.tournamentId].toString() }

        Users.selectAll().where { Users.id eq visorId }.first().toManagedUserResponse(finalIds)
    }

    fun changeOwnPassword(userId: UUID, currentPassword: String, newPassword: String) = transaction {
        val user = Users.selectAll().where { Users.id eq userId }.firstOrNull()
            ?: throw NoSuchElementException("Usuario no encontrado")
        val storedHash = user[Users.passwordHash]
        val ok = BCrypt.verifyer().verify(currentPassword.toCharArray(), storedHash).verified
        if (!ok) throw IllegalArgumentException("La contraseña actual es incorrecta")
        if (newPassword.length < 8) throw IllegalArgumentException("La nueva contraseña debe tener al menos 8 caracteres")

        val newHash = BCrypt.withDefaults().hashToString(12, newPassword.toCharArray())
        val now = OffsetDateTime.now()
        Users.update({ Users.id eq userId }) {
            it[passwordHash] = newHash
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = userId
        }
    }

    // ── Helpers ──

    private fun loadTargetInScope(id: UUID, ownerL1Id: UUID): ResultRow {
        val target = Users.selectAll()
            .where {
                (Users.id eq id) and
                    (Users.ownerL1Id eq ownerL1Id) and
                    (Users.isDeleted eq false)
            }
            .firstOrNull() ?: throw NoSuchElementException("Usuario no encontrado en este tenant")

        if (target[Users.role] == "SUPER_ADMIN" || target[Users.role] == "ADMIN_L1") {
            throw AuthorizationException("No se puede operar sobre este usuario desde aquí")
        }
        return target
    }

    private fun ResultRow.toManagedUserResponse(tournamentIds: List<String>): ManagedUserResponse =
        ManagedUserResponse(
            id = this[Users.id].toString(),
            name = this[Users.name],
            email = this[Users.email],
            role = this[Users.role],
            isActive = this[Users.isActive],
            licenseNumber = this[Users.licenseNumber],
            parentUserId = this[Users.parentUserId]?.toString(),
            createdAt = this[Users.createdAt].toString(),
            createdBy = this[Users.createdBy]?.toString(),
            tournamentIds = tournamentIds
        )
}
