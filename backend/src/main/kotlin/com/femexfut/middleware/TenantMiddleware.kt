package com.femexfut.middleware

import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.routing.*
import java.util.UUID

fun RoutingCall.getUserId(): UUID {
    val principal = principal<JWTPrincipal>() ?: throw IllegalStateException("No JWT principal found")
    return UUID.fromString(principal.payload.getClaim("userId").asString())
}

fun RoutingCall.getTenantId(): UUID {
    val principal = principal<JWTPrincipal>() ?: throw IllegalStateException("No JWT principal found")
    val tenantIdStr = principal.payload.getClaim("tenantId").asString()
    // For development: use default tenant if none in token
    if (tenantIdStr.isNullOrBlank()) {
        return UUID.fromString("a1b2c3d4-e5f6-7890-abcd-ef1234567890")  // Default tenant from seed
    }
    return UUID.fromString(tenantIdStr)
}

fun RoutingCall.getUserRole(): String {
    val principal = principal<JWTPrincipal>() ?: throw IllegalStateException("No JWT principal found")
    return principal.payload.getClaim("role").asString()
}

fun RoutingCall.isSuperAdmin(): Boolean = getUserRole() == "SUPER_ADMIN"
