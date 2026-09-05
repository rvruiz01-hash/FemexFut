package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: String,
    val ownerL1Id: String? = null,
    val email: String,
    val name: String,
    val role: UserRole,
    val avatarUrl: String? = null,
    val isActive: Boolean = true
)

/**
 * Roles del modelo nuevo (post-refactor 2026-04). SUPER_ADMIN gestiona la
 * plataforma; ADMIN_L1 es dueño de una organización (tenant); ADMIN_L2 es
 * operativo bajo un L1; DT, ARBITRO y VISOR son roles funcionales restringidos.
 */
@Serializable
enum class UserRole {
    SUPER_ADMIN,
    ADMIN_L1,
    ADMIN_L2,
    DT,
    ARBITRO,
    VISOR
}
