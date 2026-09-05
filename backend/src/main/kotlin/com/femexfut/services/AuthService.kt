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
        // Valid roles under the new model
        val roleValue = when (request.role.uppercase()) {
            "SUPER_ADMIN" -> "SUPER_ADMIN"
            "ADMIN_L1" -> "ADMIN_L1"
            "ADMIN_L2" -> "ADMIN_L2"
            "DT" -> "DT"
            "ARBITRO" -> "ARBITRO"
            "VISOR" -> "VISOR"
            else -> throw IllegalArgumentException("Invalid role: ${request.role}")
        }

        // SUPER_ADMIN has no owner. ADMIN_L1 self-references (handled post-insert).
        // Everyone else must supply an ownerL1Id.
        // TODO(FASE-2): tighten authorization — register endpoint is open for bootstrap.
        if (roleValue != "SUPER_ADMIN" && roleValue != "ADMIN_L1" && request.ownerL1Id.isNullOrBlank()) {
            throw IllegalArgumentException("ownerL1Id is required for role '$roleValue'")
        }

        // Check if email exists
        val existing = Users.selectAll().where { Users.email eq request.email }.firstOrNull()
        if (existing != null) throw IllegalArgumentException("Email already registered")

        val passwordHash = BCrypt.withDefaults().hashToString(12, request.password.toCharArray())
        val userId = UUID.randomUUID()
        val now = OffsetDateTime.now()
        val refreshToken = jwtConfig.generateRefreshToken(userId.toString())

        // Resolve ownerL1Id for the INSERT.
        //  - SUPER_ADMIN: NULL
        //  - ADMIN_L1: self-reference (set to its own id)
        //  - otros: del request
        val resolvedOwnerL1Id: UUID? = when (roleValue) {
            "SUPER_ADMIN" -> null
            "ADMIN_L1" -> userId // auto-referencia
            else -> UUID.fromString(request.ownerL1Id)
        }

        Users.insert {
            it[id] = userId
            it[ownerL1Id] = resolvedOwnerL1Id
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

        val accessToken = jwtConfig.generateAccessToken(userId.toString(), resolvedOwnerL1Id?.toString(), roleValue)

        AuthResponse(
            accessToken = accessToken,
            refreshToken = refreshToken,
            user = UserResponse(
                id = userId.toString(),
                email = request.email,
                name = request.name,
                role = roleValue,
                ownerL1Id = resolvedOwnerL1Id?.toString(),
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
        val ownerL1Id = user[Users.ownerL1Id]?.toString()
        val role = user[Users.role]

        val accessToken = jwtConfig.generateAccessToken(userId, ownerL1Id, role)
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
                ownerL1Id = ownerL1Id,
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
        val ownerL1Id = user[Users.ownerL1Id]?.toString()
        val role = user[Users.role]

        val accessToken = jwtConfig.generateAccessToken(userId, ownerL1Id, role)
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
                ownerL1Id = ownerL1Id,
                avatarUrl = user[Users.avatarUrl]
            )
        )
    }
}
