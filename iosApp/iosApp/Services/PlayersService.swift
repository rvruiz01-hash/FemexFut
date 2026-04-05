import Foundation

enum PlayersService {
    static func getAll(teamId: String? = nil) async throws -> [Player] {
        var path = "/players"
        if let teamId = teamId {
            path += "?teamId=\(teamId)"
        }
        let response: APIResponse<[Player]> = try await APIClient.shared.get(path)
        return response.data
    }

    static func getById(_ id: String) async throws -> Player {
        let response: APIResponse<Player> = try await APIClient.shared.get("/players/\(id)")
        return response.data
    }

    static func create(teamId: String, name: String, jerseyNumber: Int?, position: String) async throws -> Player {
        struct CreateBody: Codable {
            let teamId: String
            let name: String
            let jerseyNumber: Int?
            let position: String
        }
        let body = CreateBody(teamId: teamId, name: name, jerseyNumber: jerseyNumber, position: position)
        let response: APIResponse<Player> = try await APIClient.shared.post("/players", body: body)
        return response.data
    }
}
