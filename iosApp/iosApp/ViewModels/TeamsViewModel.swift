import Foundation

@Observable
class TeamsViewModel {
    var teams: [Team] = []
    var isLoading = false
    var errorMessage: String?

    func fetchTeams() async {
        isLoading = true
        errorMessage = nil
        do {
            teams = try await TeamsService.getAll()
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }

    func teamPlayers(teamId: String) async -> [Player] {
        do {
            return try await TeamsService.getPlayers(teamId: teamId)
        } catch {
            return []
        }
    }
}
