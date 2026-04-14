package com.femexfut.services

import at.favre.lib.crypto.bcrypt.BCrypt
import com.femexfut.config.AuthenticationException
import com.femexfut.config.JwtConfig
import com.femexfut.models.*
import io.ktor.server.config.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.OffsetDateTime
import java.util.UUID

class AuthService(config: ApplicationConfig) {
    private val jwtConfig = JwtConfig(config)

    fun register(request: RegisterRequest): AuthResponse = transaction {
        // Validate role strictly — reject unknown roles instead of silently defaulting
        val roleValue = when (request.role.uppercase()) {
            "SUPER_ADMIN" -> "SUPER_ADMIN"
            "ADMIN" -> "ADMIN"
            "REFEREE" -> "REFEREE"
            "DELEGATE" -> "DELEGATE"
            "VIEWER" -> "VIEWER"
            else -> throw IllegalArgumentException("Invalid role: ${request.role}")
        }

        // Every role except SUPER_ADMIN must belong to a tenant. Without this check,
        // a registration with no tenantId used to fall through to the seed tenant.
        if (roleValue != "SUPER_ADMIN" && request.tenantId.isNullOrBlank()) {
            throw IllegalArgumentException("tenantId is required for role '$roleValue'")
        }

        // Check if email exists
        val existing = Users.selectAll().where { Users.email eq request.email }.firstOrNull()
        if (existing != null) throw IllegalArgumentException("Email already registered")

        val passwordHash = BCrypt.withDefaults().hashToString(12, request.password.toCharArray())
        val userId = UUID.randomUUID()
        val now = OffsetDateTime.now()
        val refreshToken = jwtConfig.generateRefreshToken(userId.toString())

        Users.insert {
            it[id] = userId
            it[tenantId] = request.tenantId?.let { tid -> UUID.fromString(tid) }
            it[email] = request.email
            it[Users.passwordHash] = passwordHash
            it[role] = roleValue
            it[name] = request.name
            it[Users.refreshToken] = refreshToken
            it[refreshTokenExpiry] = jwtConfig.getRefreshTokenExpiry().let { d -> OffsetDateTime.ofInstant(d.toInstant(), java.time.ZoneOffset.UTC) }
            it[createdAt] = now
            it[updatedAt] = now
            it[lastModifiedAt] = now
        }

        val accessToken = jwtConfig.generateAccessToken(userId.toString(), request.tenantId, request.role)

        AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            user = UserResponse(
                id = userId.toString(),
                email = request.email,
                name = request.name,
                role = request.role,
                tenantId = request.tenantId,
                avatarUrl = null
            )
        )
    }

    fun login(request: LoginRequest): AuthResponse = transaction {
        val user = Users.selectAll().where { Users.email eq request.email }.firstOrNull()
            ?: throw AuthenticationException("Invalid email or password")

        val storedHash = user[Users.passwordHash]
        val result = BCrypt.verifyer().verify(request.password.toCharArray(), storedHash)
        if (!result.verified) throw AuthenticationException("Invalid email or password")

        if (!user[Users.isActive]) throw AuthenticationException("Account is disabled")

        val userId = user[Users.id].toString()
        val tenantId = user[Users.tenantId]?.toString()
        val role = user[Users.role]

        val accessToken = jwtConfig.generateAccessToken(userId, tenantId, role)
        val refreshToken = jwtConfig.generateRefreshToken(userId)

        // Store refresh token
        Users.update({ Users.id eq user[Users.id] }) {
            it[Users.refreshToken] = refreshToken
            it[refreshTokenExpiry] = jwtConfig.getRefreshTokenExpiry().let { d -> OffsetDateTime.ofInstant(d.toInstant(), java.time.ZoneOffset.UTC) }
            it[updatedAt] = OffsetDateTime.now()
        }

        AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            user = UserResponse(
                id = userId,
                email = user[Users.email],
                name = user[Users.name],
                role = role,
                tenantId = tenantId,
                avatarUrl = user[Users.avatarUrl]
            )
        )
    }

    fun refresh(request: RefreshRequest): AuthResponse = transaction {
        val user = Users.selectAll().where { Users.refreshToken eq request.refreshToken }.firstOrNull()
            ?: throw AuthenticationException("Invalid refresh token")

        val expiry = user[Users.refreshTokenExpiry]
        if (expiry != null && expiry.isBefore(OffsetDateTime.now())) {
            throw AuthenticationException("Refresh token expired")
        }

        val userId = user[Users.id].toString()
        val tenantId = user[Users.tenantId]?.toString()
        val role = user[Users.role]

        val accessToken = jwtConfig.generateAccessToken(userId, tenantId, role)
        val newRefreshToken = jwtConfig.generateRefreshToken(userId)

        Users.update({ Users.id eq user[Users.id] }) {
            it[Users.refreshToken] = newRefreshToken
            it[refreshTokenExpiry] = jwtConfig.getRefreshTokenExpiry().let { d -> OffsetDateTime.ofInstant(d.toInstant(), java.time.ZoneOffset.UTC) }
            it[updatedAt] = OffsetDateTime.now()
        }

        AuthResponse(
            accessToken = accessToken,
            refreshToken = newRefreshToken,
            user = UserResponse(
                id = userId,
                email = user[Users.email],
                name = user[Users.name],
                role = role,
                tenantId = tenantId,
                avatarUrl = user[Users.avatarUrl]
            )
        )
    }
}
