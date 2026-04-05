import Foundation

@Observable
class StandingsViewModel {
    var standings: [Standing] = []
    var tournaments: [Tournament] = []
    var selectedTournamentId: String?
    var isLoading = false
    var errorMessage: String?

    func fetchTournaments() async {
        do {
            tournaments = try await TournamentsService.getAll()
            // Auto-select first active tournament
            if selectedTournamentId == nil {
                selectedTournamentId = tournaments.first(where: { $0.status == "ACTIVE" })?.id ?? tournaments.first?.id
            }
            if let id = selectedTournamentId {
                await fetchStandings(tournamentId: id)
            }
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func fetchStandings(tournamentId: String) async {
        isLoading = true
        errorMessage = nil
        do {
            standings = try await TournamentsService.getStandings(tournamentId: tournamentId)
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }
}
