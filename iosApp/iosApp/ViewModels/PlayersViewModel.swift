import Foundation

@Observable
class PlayersViewModel {
    var players: [Player] = []
    var isLoading = false
    var errorMessage: String?
    var selectedPosition: String?

    var filteredPlayers: [Player] {
        guard let pos = selectedPosition else { return players }
        return players.filter { $0.position == pos }
    }

    func fetchPlayers(teamId: String? = nil) async {
        isLoading = true
        errorMessage = nil
        do {
            players = try await PlayersService.getAll(teamId: teamId)
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }
}
