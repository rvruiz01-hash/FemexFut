import Foundation

enum TeamsService {
    static func getAll() async throws -> [Team] {
        let response: APIResponse<[Team]> = try await APIClient.shared.get("/teams")
        return response.data
    }

    static func getById(_ id: String) async throws -> Team {
        let response: APIResponse<Team> = try await APIClient.shared.get("/teams/\(id)")
        return response.data
    }

    static func getPlayers(teamId: String) async throws -> [Player] {
        let response: APIResponse<[Player]> = try await APIClient.shared.get("/teams/\(teamId)/players")
        return response.data
    }

    static func create(name: String, shortName: String?) async throws -> Team {
        let body: [String: String?] = ["name": name, "shortName": shortName]
        let response: APIResponse<Team> = try await APIClient.shared.post("/teams", body: body)
        return response.data
    }
}
