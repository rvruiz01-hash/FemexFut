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
    if (tenantIdStr.isNullOrBlank()) throw IllegalStateException("No tenant ID in token")
    return UUID.fromString(tenantIdStr)
}

fun RoutingCall.getUserRole(): String {
    val principal = principal<JWTPrincipal>() ?: throw IllegalStateException("No JWT principal found")
    return principal.payload.getClaim("role").asString()
}

fun RoutingCall.isSuperAdmin(): Boolean = getUserRole() == "SUPER_ADMIN"
