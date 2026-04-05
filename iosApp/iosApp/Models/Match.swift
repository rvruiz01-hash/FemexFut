import Foundation

struct Match: Codable, Identifiable {
    let id: String
    let tenantId: String?
    let tournamentId: String?
    let homeTeamId: String
    let awayTeamId: String
    let homeTeamName: String?
    let awayTeamName: String?
    let venueId: String?
    let refereeId: String?
    let matchDate: String
    let status: String
    let homeScore: Int
    let awayScore: Int
    let matchday: Int?
    let round: String?
    let createdAt: String?
    let updatedAt: String?

    var statusLabel: String {
        switch status {
        case "SCHEDULED": return "Programado"
        case "LIVE": return "En Vivo"
        case "FINISHED": return "Finalizado"
        case "POSTPONED": return "Pospuesto"
        case "CANCELLED": return "Cancelado"
        default: return status
        }
    }

    var formattedDate: String {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        guard let date = formatter.date(from: matchDate) else {
            // Try without fractional seconds
            formatter.formatOptions = [.withInternetDateTime]
            guard let date = formatter.date(from: matchDate) else { return matchDate }
            return formatDate(date)
        }
        return formatDate(date)
    }

    private func formatDate(_ date: Date) -> String {
        let df = DateFormatter()
        df.locale = Locale(identifier: "es_MX")
        df.dateFormat = "EEE d MMM, HH:mm"
        return df.string(from: date)
    }
}
