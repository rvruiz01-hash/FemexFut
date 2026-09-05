package com.femexfut.middleware

import com.femexfut.config.AuthenticationException
import com.femexfut.config.AuthorizationException
import com.femexfut.models.DtTeams
import com.femexfut.models.MatchReferees
import com.femexfut.models.Teams
import com.femexfut.models.Tournaments
import com.femexfut.models.VisorTournaments
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

// NOTA: el archivo mantiene el nombre "TenantMiddleware.kt" por ahora;
// el concepto de "tenant" ahora es el ADMIN_L1 user (ownerL1Id).
// Se renombrará en un pass de pulido posterior.

/**
 * Header que permite al SUPER_ADMIN impersonar a un ADMIN_L1 específico.
 * El frontend lo manda cuando el super admin clickea "Ver como [organización]".
 * Sólo se honra si el token pertenece a un SUPER_ADMIN; para cualquier otro
 * rol se ignora (evita que un L2 curiouso falsifique el header).
 */
const val IMPERSONATE_HEADER = "X-Impersonate-L1"

private fun RoutingCall.requirePrincipal(): JWTPrincipal =
    principal<JWTPrincipal>() ?: throw AuthenticationException("No JWT principal found")

fun RoutingCall.getUserId(): UUID {
    val claim = requirePrincipal().payload.getClaim("userId")?.asString()
    if (claim.isNullOrBlank()) throw AuthenticationException("Token is missing userId claim")
    return UUID.fromString(claim)
}

/**
 * Returns the effective ADMIN_L1 owner UUID for the current request.
 *
 * Resolution order:
 *  1. If caller is SUPER_ADMIN AND sends `X-Impersonate-L1` header → use that.
 *  2. Otherwise use the `ownerL1Id` claim from the JWT.
 *
 * Throws 403 if neither is available (e.g. SUPER_ADMIN without impersonation
 * header trying to access a tenant-scoped endpoint). Use [getOwnerL1IdOrNull]
 * if the endpoint allows platform-level access.
 */
fun RoutingCall.getOwnerL1Id(): UUID {
    val effective = resolveEffectiveOwnerL1Id()
    if (effective == null) {
        throw AuthorizationException("This endpoint requires an L1-bound user (missing impersonation for SUPER_ADMIN)")
    }
    return effective
}

fun RoutingCall.getOwnerL1IdOrNull(): UUID? = resolveEffectiveOwnerL1Id()

private fun RoutingCall.resolveEffectiveOwnerL1Id(): UUID? {
    val role = requirePrincipal().payload.getClaim("role")?.asString()
    if (role == "SUPER_ADMIN") {
        val impersonated = request.headers[IMPERSONATE_HEADER]
        if (!impersonated.isNullOrBlank()) {
            return try {
                UUID.fromString(impersonated)
            } catch (_: IllegalArgumentException) {
                throw AuthorizationException("Invalid $IMPERSONATE_HEADER header value")
            }
        }
        // SUPER_ADMIN sin impersonar: no tiene scope de tenant
        return null
    }
    // Resto de roles: usar el claim del JWT
    val claim = requirePrincipal().payload.getClaim("ownerL1Id")?.asString()
    return if (claim.isNullOrBlank()) null else UUID.fromString(claim)
}

fun RoutingCall.getUserRole(): String {
    val claim = requirePrincipal().payload.getClaim("role")?.asString()
    if (claim.isNullOrBlank()) throw AuthenticationException("Token is missing role claim")
    return claim
}

fun RoutingCall.isSuperAdmin(): Boolean = getUserRole() == "SUPER_ADMIN"

/**
 * Throws 403 if the authenticated user's role is not in [allowed].
 * Usage: `call.requireRole("ADMIN_L1", "SUPER_ADMIN")` at the top of a handler.
 */
fun RoutingCall.requireRole(vararg allowed: String) {
    val role = getUserRole()
    if (role !in allowed) {
        throw AuthorizationException("Role '$role' is not allowed for this operation")
    }
}

// Roles que pueden gestionar todo el tenant (admin completo).
// SUPER_ADMIN cae acá sólo si está impersonando (porque getOwnerL1Id() ya
// validó el header). El check del rol es directo desde el JWT.
fun RoutingCall.isFullAdminInTenant(): Boolean {
    val role = getUserRole()
    return role == "ADMIN_L1" || role == "ADMIN_L2" || role == "SUPER_ADMIN"
}

// Throws 403 si no es full admin (L1, L2, o SUPER_ADMIN impersonando).
fun RoutingCall.requireFullAdmin() {
    if (!isFullAdminInTenant()) {
        throw AuthorizationException("Esta operación requiere rol administrativo")
    }
}

/**
 * Permite la operación si el caller es full admin (L1/L2/SUPER) o si es DT
 * y el [teamId] está en sus dt_teams. Usado para POST/PUT/DELETE de Players,
 * donde un DT puede gestionar jugadores SÓLO de sus equipos asignados.
 */
fun RoutingCall.requireDtOrFullAdmin(teamId: UUID) {
    if (isFullAdminInTenant()) return
    if (getUserRole() == "DT") {
        val userId = getUserId()
        val isAssigned = transaction {
            DtTeams.selectAll().where {
                (DtTeams.userId eq userId) and (DtTeams.teamId eq teamId)
            }.any()
        }
        if (isAssigned) return
    }
    throw AuthorizationException("No autorizado a operar sobre este equipo")
}

/**
 * Permite la operación si el caller es full admin (L1/L2/SUPER) o si es
 * ARBITRO asignado al partido (cualquier rol del match_referees pivot).
 * Usado para PUT /matches/{id} y POST /matches/{id}/events por parte de árbitros.
 */
fun RoutingCall.requireArbitroOrFullAdmin(matchId: UUID) {
    if (isFullAdminInTenant()) return
    if (getUserRole() == "ARBITRO") {
        val userId = getUserId()
        val isAssigned = transaction {
            MatchReferees.selectAll().where {
                (MatchReferees.matchId eq matchId) and (MatchReferees.userId eq userId)
            }.any()
        }
        if (isAssigned) return
    }
    throw AuthorizationException("No autorizado a editar este partido")
}

/**
 * Devuelve true si el caller puede VER el torneo según su rol:
 *  - Full admin (L1/L2/SUPER) o ARBITRO → siempre (dentro de su tenant)
 *  - DT → si tiene al menos un equipo asignado en ese torneo
 *  - VISOR → si el torneo está en su visor_tournaments
 *
 * Asume que el row ya fue filtrado por ownerL1Id; este check valida la
 * visibilidad ADICIONAL por rol. Útil para NotFoundException-en-vez-de-403
 * en endpoints de lectura por id.
 */
fun RoutingCall.canSeeTournament(tournamentId: UUID, ownerL1Id: UUID): Boolean {
    val role = getUserRole()
    if (isFullAdminInTenant() || role == "ARBITRO") return true
    val userId = getUserId()
    return transaction {
        when (role) {
            "DT" -> Teams.selectAll().where {
                (Teams.tournamentId eq tournamentId) and
                (Teams.ownerL1Id eq ownerL1Id) and
                (Teams.id inSubQuery DtTeams.select(DtTeams.teamId).where { DtTeams.userId eq userId })
            }.any()
            "VISOR" -> VisorTournaments.selectAll().where {
                (VisorTournaments.userId eq userId) and (VisorTournaments.tournamentId eq tournamentId)
            }.any()
            else -> false
        }
    }
}

/**
 * Devuelve true si el caller puede VER el equipo según su rol:
 *  - Full admin (L1/L2/SUPER) o ARBITRO → siempre (dentro de su tenant)
 *  - DT → si está asignado en dt_teams a ese equipo
 *  - VISOR → si el torneo del equipo está en su visor_tournaments
 */
fun RoutingCall.canSeeTeam(teamId: UUID, ownerL1Id: UUID): Boolean {
    val role = getUserRole()
    if (isFullAdminInTenant() || role == "ARBITRO") return true
    val userId = getUserId()
    return transaction {
        when (role) {
            "DT" -> DtTeams.selectAll().where {
                (DtTeams.userId eq userId) and (DtTeams.teamId eq teamId)
            }.any()
            "VISOR" -> Teams.selectAll().where {
                (Teams.id eq teamId) and
                (Teams.ownerL1Id eq ownerL1Id) and
                (Teams.tournamentId inSubQuery
                    VisorTournaments.select(VisorTournaments.tournamentId).where { VisorTournaments.userId eq userId })
            }.any()
            else -> false
        }
    }
}
