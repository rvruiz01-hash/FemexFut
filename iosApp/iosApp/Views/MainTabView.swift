import SwiftUI

struct MainTabView: View {
    @Environment(AuthViewModel.self) private var authVM

    var body: some View {
        TabView {
            Tab("Dashboard", systemImage: "square.grid.2x2.fill") {
                NavigationStack {
                    DashboardView()
                }
            }

            Tab("Equipos", systemImage: "shield.fill") {
                NavigationStack {
                    TeamsListView()
                }
            }

            Tab("Jugadores", systemImage: "person.3.fill") {
                NavigationStack {
                    PlayersListView()
                }
            }

            Tab("Torneos", systemImage: "trophy.fill") {
                NavigationStack {
                    TournamentsListView()
                }
            }

            Tab("Partidos", systemImage: "sportscourt.fill") {
                NavigationStack {
                    MatchesListView()
                }
            }
        }
        .tint(.primaryGreen)
    }
}
