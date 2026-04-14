package com.femexfut.config

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.config.*
import java.util.*

class JwtConfig(config: ApplicationConfig) {
    val secret: String = config.property("jwt.secret").getString()
    val issuer: String = config.property("jwt.issuer").getString()
    val audience: String = config.property("jwt.audience").getString()
    val realm: String = config.property("jwt.realm").getString()
    private val accessTokenExpiry: Long = config.property("jwt.accessTokenExpiry").getString().toLong()
    private val refreshTokenExpiry: Long = config.property("jwt.refreshTokenExpiry").getString().toLong()

    fun generateAccessToken(userId: String, tenantId: String?, role: String): String {
        val builder = JWT.create()
            .withAudience(audience)
            .withIssuer(issuer)
            .withClaim("userId", userId)
            .withClaim("role", role)
            .withClaim("type", "access")
            .withExpiresAt(Date(System.currentTimeMillis() + accessTokenExpiry))
        // Omit tenantId claim entirely when absent — never write "" as a sentinel,
        // because an empty claim is indistinguishable from a missing one to callers.
        if (!tenantId.isNullOrBlank()) {
            builder.withClaim("tenantId", tenantId)
        }
        return builder.sign(Algorithm.HMAC256(secret))
    }

    fun generateRefreshToken(userId: String): String {
        return JWT.create()
            .withAudience(audience)
            .withIssuer(issuer)
            .withClaim("userId", userId)
            .withClaim("type", "refresh")
            .withExpiresAt(Date(System.currentTimeMillis() + refreshTokenExpiry))
            .sign(Algorithm.HMAC256(secret))
    }

    fun getRefreshTokenExpiry(): Date {
        return Date(System.currentTimeMillis() + refreshTokenExpiry)
    }

    val verifier = JWT.require(Algorithm.HMAC256(secret))
        .withAudience(audience)
        .withIssuer(issuer)
        .build()
}
