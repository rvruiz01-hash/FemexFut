package com.femexfut.middleware

import com.femexfut.config.AuthenticationException
import com.femexfut.config.AuthorizationException
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.routing.*
import java.util.UUID

private fun RoutingCall.requirePrincipal(): JWTPrincipal =
    principal<JWTPrincipal>() ?: throw AuthenticationException("No JWT principal found")

fun RoutingCall.getUserId(): UUID {
    val claim = requirePrincipal().payload.getClaim("userId")?.asString()
    if (claim.isNullOrBlank()) throw AuthenticationException("Token is missing userId claim")
    return UUID.fromString(claim)
}

/**
 * Returns the tenant UUID bound to the authenticated user.
 * Throws 403 if the token has no tenant scope. Use [getTenantIdOrNull]
 * when the endpoint is intentionally accessible to tenant-less users
 * (for example, SUPER_ADMIN operating at platform level).
 */
fun RoutingCall.getTenantId(): UUID {
    val claim = requirePrincipal().payload.getClaim("tenantId")?.asString()
    if (claim.isNullOrBlank()) {
        throw AuthorizationException("This endpoint requires a tenant-bound user")
    }
    return UUID.fromString(claim)
}

fun RoutingCall.getTenantIdOrNull(): UUID? {
    val claim = requirePrincipal().payload.getClaim("tenantId")?.asString()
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
 * Usage: `call.requireRole("ADMIN", "SUPER_ADMIN")` at the top of a handler.
 */
fun RoutingCall.requireRole(vararg allowed: String) {
    val role = getUserRole()
    if (role !in allowed) {
        throw AuthorizationException("Role '$role' is not allowed for this operation")
    }
}
