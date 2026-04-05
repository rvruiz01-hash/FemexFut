import Foundation

struct Player: Codable, Identifiable {
    let id: String
    let tenantId: String?
    let teamId: String
    let name: String
    let jerseyNumber: Int?
    let position: String
    let birthDate: String?
    let curp: String?
    let photoUrl: String?
    let isActive: Bool?
    let createdAt: String?
    let updatedAt: String?

    var positionLabel: String {
        switch position {
        case "GK": return "Portero"
        case "DEF": return "Defensa"
        case "MID": return "Mediocampista"
        case "FWD": return "Delantero"
        default: return position
        }
    }
}
