package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: String,
    val tenantId: String? = null,
    val email: String,
    val name: String,
    val role: UserRole,
    val avatarUrl: String? = null,
    val isActive: Boolean = true
)

@Serializable
enum class UserRole {
    SUPER_ADMIN,
    ADMIN,
    REFEREE,
    DELEGATE,
    VIEWER
}
