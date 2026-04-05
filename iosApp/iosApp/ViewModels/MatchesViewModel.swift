import Foundation

@Observable
class MatchesViewModel {
    var matches: [Match] = []
    var isLoading = false
    var errorMessage: String?

    var matchesByDay: [(Int, [Match])] {
        let grouped = Dictionary(grouping: matches) { $0.matchday ?? 0 }
        return grouped.sorted { $0.key < $1.key }
    }

    func fetchMatches(tournamentId: String? = nil) async {
        isLoading = true
        errorMessage = nil
        do {
            matches = try await MatchesService.getAll(tournamentId: tournamentId)
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }
}
