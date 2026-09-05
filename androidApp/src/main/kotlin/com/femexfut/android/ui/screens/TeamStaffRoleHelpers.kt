package com.femexfut.android.ui.screens

import androidx.compose.ui.graphics.Color
import com.femexfut.domain.entities.TeamStaffRole

fun teamStaffRoleLabel(role: TeamStaffRole): String = when (role) {
    TeamStaffRole.DIRECTOR_TECNICO -> "Director Técnico"
    TeamStaffRole.AUXILIAR_TECNICO -> "Auxiliar Técnico"
    TeamStaffRole.PREPARADOR_FISICO -> "Preparador Físico"
    TeamStaffRole.ENTRENADOR_PORTEROS -> "Entrenador de Porteros"
    TeamStaffRole.MEDICO -> "Médico"
    TeamStaffRole.FISIOTERAPEUTA -> "Fisioterapeuta"
    TeamStaffRole.DELEGADO -> "Delegado"
    TeamStaffRole.UTILERO -> "Utilero"
}

fun teamStaffRoleColor(role: TeamStaffRole): Color = when (role) {
    TeamStaffRole.DIRECTOR_TECNICO -> Color(0xFF1976D2)
    TeamStaffRole.AUXILIAR_TECNICO -> Color(0xFF388E3C)
    TeamStaffRole.PREPARADOR_FISICO -> Color(0xFFF57C00)
    TeamStaffRole.ENTRENADOR_PORTEROS -> Color(0xFF7B1FA2)
    TeamStaffRole.MEDICO -> Color(0xFFD32F2F)
    TeamStaffRole.FISIOTERAPEUTA -> Color(0xFF00838F)
    TeamStaffRole.DELEGADO -> Color(0xFF5D4037)
    TeamStaffRole.UTILERO -> Color(0xFF455A64)
}
