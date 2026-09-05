package com.femexfut.domain.entities

import kotlinx.serialization.Serializable

/**
 * Un equipo pertenece a UN torneo (tournamentId NOT NULL en el schema nuevo).
 * Para tener el mismo equipo en varios torneos se usa la feature "replicar"
 * que crea un nuevo Team con los mismos datos.
 *
 * dtUserId: usuario con role=DT asignado (administrador del equipo). null = sin DT.
 * dtName: nombre del DT (sale del JOIN; sólo lectura, ignorado en POST/PUT).
 */
@Serializable
data class Team(
    val id: String,
    val ownerL1Id: String,
    val tournamentId: String,
    val name: String,
    val shortName: String? = null,
    val logoUrl: String? = null,
    val colors: String = "{}",
    val dtUserId: String? = null,
    val dtName: String? = null,
    val syncVersion: Long = 1,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val isDeleted: Boolean = false
)
