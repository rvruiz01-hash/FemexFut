package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

/**
 * Cuerpo técnico del equipo. Una persona por fila.
 * Pueden haber múltiples filas con el mismo role en el mismo team.
 */
@Serializable
data class TeamStaff(
    val id: String,
    val ownerL1Id: String,
    val teamId: String,
    val name: String,
    val role: TeamStaffRole,
    val photoUrl: String? = null,
    val isActive: Boolean = true,
    val syncVersion: Long = 1
)

@Serializable
enum class TeamStaffRole {
    DIRECTOR_TECNICO,
    AUXILIAR_TECNICO,
    PREPARADOR_FISICO,
    ENTRENADOR_PORTEROS,
    MEDICO,
    FISIOTERAPEUTA,
    DELEGADO,
    UTILERO
}
