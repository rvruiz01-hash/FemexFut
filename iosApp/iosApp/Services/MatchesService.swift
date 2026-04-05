import Foundation

enum MatchesService {
    static func getAll(tournamentId: String? = nil, matchday: Int? = nil) async throws -> [Match] {
        var params: [String] = []
        if let t = tournamentId { params.append("tournamentId=\(t)") }
        if let m = matchday { params.append("matchday=\(m)") }
        let query = params.isEmpty ? "" : "?\(params.joined(separator: "&"))"
        let response: APIResponse<[Match]> = try await APIClient.shared.get("/matches\(query)")
        return response.data
    }

    static func getEvents(matchId: String) async throws -> [MatchEvent] {
        let response: APIResponse<[MatchEvent]> = try await APIClient.shared.get("/matches/\(matchId)/events")
        return response.data
    }

    static func addEvent(matchId: String, type: String, playerId: String?, teamId: String, minute: Int) async throws {
        struct Body: Codable {
            let type: String
            let playerId: String?
            let teamId: String
            let minute: Int
        }
        let _: APIResponse<String> = try await APIClient.shared.post(
            "/matches/\(matchId)/events",
            body: Body(type: type, playerId: playerId, teamId: teamId, minute: minute)
        )
    }
}
