package com.femexfut.services

import at.favre.lib.crypto.bcrypt.BCrypt
import com.femexfut.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

/**
 * Gestiona ADMIN_L1 "organizaciones". Sólo accesible por SUPER_ADMIN.
 *
 * Flujo de creación:
 *   1. El super admin pide crear una organización.
 *   2. Si el slug colisiona y el cliente no aceptó auto-sugerencia → 409.
 *      El cliente muestra la sugerencia y reenvía con `acceptAutoSlug=true`.
 *   3. Se crea el user con role=ADMIN_L1 y se auto-referencia (owner_l1_id = id).
 */
class OrganizationService {

    fun list(): List<OrganizationResponse> = transaction {
        Users.selectAll()
            .where { (Users.role eq "ADMIN_L1") and (Users.isDeleted eq false) }
            .orderBy(Users.createdAt, SortOrder.DESC)
            .map { it.toOrganizationResponse() }
    }

    fun getById(id: UUID): OrganizationResponse? = transaction {
        Users.selectAll()
            .where { (Users.id eq id) and (Users.role eq "ADMIN_L1") and (Users.isDeleted eq false) }
            .firstOrNull()
            ?.toOrganizationResponse()
    }

    /**
     * Chequea disponibilidad de un slug.
     * Si está libre: available=true, suggestion=pedido.
     * Si está en uso: available=false, suggestion=próximo libre (ej: "liga-norte" → "liga-norte-2").
     */
    fun checkSlug(requested: String): SlugCheckResponse = transaction {
        val normalized = normalizeSlug(requested)
        if (!slugExists(normalized)) {
            return@transaction SlugCheckResponse(available = true, suggestion = normalized)
        }
        SlugCheckResponse(available = false, suggestion = nextFreeSlug(normalized))
    }

    /**
     * Crea una organización. Si el slug colisiona y `acceptAutoSlug=false`, tira error.
     * Devuelve el slug efectivamente usado (puede diferir del pedido si se aceptó auto-sugerencia).
     */
    fun create(request: OrganizationRequest, createdBy: UUID): OrganizationResponse = transaction {
        // Email único (global)
        val existingEmail = Users.selectAll().where { Users.email eq request.email }.firstOrNull()
        if (existingEmail != null) {
            throw IllegalArgumentException("El email '${request.email}' ya está registrado")
        }

        val normalized = normalizeSlug(request.organizationSlug)
        val effectiveSlug = if (slugExists(normalized)) {
            if (!request.acceptAutoSlug) {
                // El cliente debe confirmar aceptación de la sugerencia antes de proceder
                throw SlugConflictException(suggestion = nextFreeSlug(normalized))
            }
            nextFreeSlug(normalized)
        } else {
            normalized
        }

        val userId = UUID.randomUUID()
        val now = OffsetDateTime.now()
        val passwordHash = BCrypt.withDefaults().hashToString(12, request.password.toCharArray())

        Users.insert {
            it[id] = userId
            it[email] = request.email
            it[Users.passwordHash] = passwordHash
            it[name] = request.adminName
            it[role] = "ADMIN_L1"
            it[parentUserId] = createdBy
            it[ownerL1Id] = userId  // auto-referencia: el L1 es su propio owner
            it[organizationName] = request.organizationName
            it[organizationSlug] = effectiveSlug
            it[organizationLogoUrl] = request.organizationLogoUrl
            it[isActive] = true
            it[createdAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[Users.createdBy] = createdBy
            it[lastModifiedBy] = createdBy
        }

        Users.selectAll().where { Users.id eq userId }.first().toOrganizationResponse()
    }

    /**
     * Habilita o inhabilita una organización. Inhabilitar bloquea login + oculta data
     * pero conserva todo en DB (reversible).
     */
    fun toggleActive(id: UUID, actorId: UUID): OrganizationResponse = transaction {
        val existing = Users.selectAll()
            .where { (Users.id eq id) and (Users.role eq "ADMIN_L1") and (Users.isDeleted eq false) }
            .firstOrNull() ?: throw NoSuchElementException("Organización no encontrada")

        val newState = !existing[Users.isActive]
        val now = OffsetDateTime.now()

        Users.update({ Users.id eq id }) {
            it[isActive] = newState
            it[updatedAt] = now
            it[lastModifiedAt] = now
            it[lastModifiedBy] = actorId
        }

        Users.selectAll().where { Users.id eq id }.first().toOrganizationResponse()
    }

    /**
     * Hard delete en cascada. Elimina TODO sin rastro:
     *  L2s/DTs/árbitros/visores bajo este L1, torneos, equipos, jugadores,
     *  partidos, eventos, venues, pivotes.
     *
     * Orden respetando FKs:
     *   1. match_events (→ matches)
     *   2. match_referees (→ matches)
     *   3. matches (→ tournaments, teams)
     *   4. dt_teams (→ teams)
     *   5. visor_tournaments (→ tournaments)
     *   6. players (→ teams)
     *   7. teams (→ tournaments)
     *   8. tournaments
     *   9. venues
     *  10. users (no-L1 bajo este L1)
     *  11. el L1 propio
     */
    fun deleteCascade(id: UUID) = transaction {
        val existing = Users.selectAll()
            .where { (Users.id eq id) and (Users.role eq "ADMIN_L1") }
            .firstOrNull() ?: throw NoSuchElementException("Organización no encontrada")

        // 1. match_events — FK cascada desde matches que pertenecen a este owner
        exec("""
            DELETE FROM match_events
            WHERE match_id IN (SELECT id FROM matches WHERE owner_l1_id = '$id')
        """.trimIndent())

        // 2. match_referees
        exec("""
            DELETE FROM match_referees
            WHERE match_id IN (SELECT id FROM matches WHERE owner_l1_id = '$id')
        """.trimIndent())

        // 3. matches
        exec("DELETE FROM matches WHERE owner_l1_id = '$id'")

        // 4. dt_teams (asignaciones de DT a equipos de este owner)
        exec("""
            DELETE FROM dt_teams
            WHERE team_id IN (SELECT id FROM teams WHERE owner_l1_id = '$id')
        """.trimIndent())

        // 5. visor_tournaments
        exec("""
            DELETE FROM visor_tournaments
            WHERE tournament_id IN (SELECT id FROM tournaments WHERE owner_l1_id = '$id')
        """.trimIndent())

        // 6. players
        exec("DELETE FROM players WHERE owner_l1_id = '$id'")

        // 7. teams
        exec("DELETE FROM teams WHERE owner_l1_id = '$id'")

        // 8. tournaments
        exec("DELETE FROM tournaments WHERE owner_l1_id = '$id'")

        // 9. venues
        exec("DELETE FROM venues WHERE owner_l1_id = '$id'")

        // 10. users bajo este L1 (L2, DT, ARBITRO, VISOR) — excluyendo el L1 propio
        exec("DELETE FROM users WHERE owner_l1_id = '$id' AND id <> '$id'")

        // 11. el L1 propio
        exec("DELETE FROM users WHERE id = '$id'")
    }

    // ── Helpers ──

    private fun normalizeSlug(raw: String): String =
        raw.trim().lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
            .ifEmpty { "org" }

    private fun slugExists(slug: String): Boolean =
        Users.selectAll().where { Users.organizationSlug eq slug }.empty().not()

    private fun nextFreeSlug(base: String): String {
        var n = 2
        while (slugExists("$base-$n")) n++
        return "$base-$n"
    }

    private fun ResultRow.toOrganizationResponse(): OrganizationResponse =
        OrganizationResponse(
            id = this[Users.id].toString(),
            adminName = this[Users.name],
            email = this[Users.email],
            organizationName = this[Users.organizationName] ?: "",
            organizationSlug = this[Users.organizationSlug] ?: "",
            organizationLogoUrl = this[Users.organizationLogoUrl],
            isActive = this[Users.isActive],
            createdAt = this[Users.createdAt].toString(),
            createdBy = this[Users.createdBy]?.toString()
        )
}

/**
 * Se lanza cuando el slug pedido ya existe y el cliente no aceptó la sugerencia.
 * La ruta devuelve HTTP 409 con la sugerencia en el body.
 */
class SlugConflictException(val suggestion: String) :
    RuntimeException("Slug already taken; suggested: $suggestion")
