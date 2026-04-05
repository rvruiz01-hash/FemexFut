import Foundation

enum TournamentsService {
    static func getAll() async throws -> [Tournament] {
        let response: APIResponse<[Tournament]> = try await APIClient.shared.get("/tournaments")
        return response.data
    }

    static func getById(_ id: String) async throws -> Tournament {
        let response: APIResponse<Tournament> = try await APIClient.shared.get("/tournaments/\(id)")
        return response.data
    }

    static func getStandings(tournamentId: String) async throws -> [Standing] {
        let response: APIResponse<[Standing]> = try await APIClient.shared.get("/tournaments/\(tournamentId)/standings")
        return response.data
    }

    static func generateFixtures(tournamentId: String, doubleRound: Bool = true) async throws {
        struct Body: Codable {
            let tournamentId: String
            let doubleRound: Bool
        }
        let _: APIResponse<String> = try await APIClient.shared.post(
            "/tournaments/\(tournamentId)/generate-fixtures",
            body: Body(tournamentId: tournamentId, doubleRound: doubleRound)
        )
    }
}
