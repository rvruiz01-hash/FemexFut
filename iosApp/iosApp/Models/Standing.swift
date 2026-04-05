import Foundation

struct Standing: Codable, Identifiable {
    var id: String { teamId }
    let position: Int
    let teamId: String
    let teamName: String
    let played: Int
    let won: Int
    let drawn: Int
    let lost: Int
    let goalsFor: Int
    let goalsAgainst: Int
    let goalDifference: Int
    let points: Int
}
