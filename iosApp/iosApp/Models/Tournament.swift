import Foundation

struct Tournament: Codable, Identifiable {
    let id: String
    let tenantId: String?
    let name: String
    let format: String?
    let status: String?
    let maxTeams: Int?
    let startDate: String?
    let endDate: String?
    let createdAt: String?
    let updatedAt: String?

    var statusLabel: String {
        switch status {
        case "DRAFT": return "Borrador"
        case "ACTIVE": return "Activo"
        case "FINISHED": return "Finalizado"
        case "CANCELLED": return "Cancelado"
        default: return status ?? "Desconocido"
        }
    }

    var formatLabel: String {
        switch format {
        case "LEAGUE": return "Liga"
        case "KNOCKOUT": return "Eliminatoria"
        case "GROUP_STAGE": return "Fase de Grupos"
        default: return format ?? "N/A"
        }
    }
}
