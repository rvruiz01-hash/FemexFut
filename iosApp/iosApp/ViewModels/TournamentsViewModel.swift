import Foundation

@Observable
class TournamentsViewModel {
    var tournaments: [Tournament] = []
    var isLoading = false
    var errorMessage: String?

    func fetchTournaments() async {
        isLoading = true
        errorMessage = nil
        do {
            tournaments = try await TournamentsService.getAll()
        } catch {
            errorMessage = error.localizedDescription
        }
        isLoading = false
    }
}
