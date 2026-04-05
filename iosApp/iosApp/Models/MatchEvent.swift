import Foundation

struct MatchEvent: Codable, Identifiable {
    let id: String
    let matchId: String
    let type: String
    let playerId: String?
    let playerName: String?
    let teamId: String
    let teamName: String?
    let minute: Int
    let description: String?
    let createdAt: String?

    var typeEmoji: String {
        switch type {
        case "GOAL": return "⚽"
        case "OWN_GOAL": return "⚽🔴"
        case "YELLOW_CARD": return "🟨"
        case "RED_CARD": return "🟥"
        case "SUBSTITUTION": return "🔄"
        case "PENALTY": return "⚽🅿️"
        default: return "📋"
        }
    }

    var typeLabel: String {
        switch type {
        case "GOAL": return "Gol"
        case "OWN_GOAL": return "Autogol"
        case "YELLOW_CARD": return "Tarjeta Amarilla"
        case "RED_CARD": return "Tarjeta Roja"
        case "SUBSTITUTION": return "Sustitucion"
        case "PENALTY": return "Penal"
        default: return type
        }
    }
}
