import SwiftUI

struct DashboardView: View {
    @Environment(AuthViewModel.self) private var authVM
    @State private var teams: [Team] = []
    @State private var players: [Player] = []
    @State private var matches: [Match] = []
    @State private var standings: [Standing] = []
    @State private var tournaments: [Tournament] = []
    @State private var isLoading = true

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                // Stats Grid
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                    StatCardView(title: "Equipos", value: "\(teams.count)", icon: "shield.fill", color: .blue)
                    StatCardView(title: "Jugadores", value: "\(players.count)", icon: "person.3.fill", color: .primaryGreen)
                    StatCardView(title: "Partidos", value: "\(matches.count)", icon: "sportscourt.fill", color: .purple)
                    StatCardView(title: "Torneos", value: "\(tournaments.count)", icon: "trophy.fill", color: .orange)
                }

                // Mini Standings
                if !standings.isEmpty {
                    VStack(alignment: .leading, spacing: 12) {
                        Text("Tabla de Posiciones")
                            .font(.headline)

                        VStack(spacing: 0) {
                            ForEach(Array(standings.prefix(5).enumerated()), id: \.element.teamId) { idx, row in
                                HStack {
                                    Text("\(row.position)")
                                        .font(.caption.bold())
                                        .frame(width: 24)
                                        .foregroundStyle(idx < 2 ? .primaryGreen : .secondary)
                                    Text(row.teamName)
                                        .font(.subheadline)
                                        .lineLimit(1)
                                    Spacer()
                                    Text("\(row.points) pts")
                                        .font(.subheadline.bold())
                                        .foregroundStyle(.primaryGreen)
                                }
                                .padding(.vertical, 10)
                                .padding(.horizontal, 12)
                                if idx < min(4, standings.count - 1) {
                                    Divider()
                                }
                            }
                        }
                        .background(.white)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .shadow(color: .black.opacity(0.05), radius: 5, y: 2)
                    }
                }

                // Welcome
                VStack(alignment: .leading, spacing: 8) {
                    Text("Bienvenido, \(authVM.user?.name ?? "Admin")")
                        .font(.headline)
                    Text("Desde aqui puedes administrar tus ligas, equipos, jugadores y partidos.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(16)
                .background(.white)
                .clipShape(RoundedRectangle(cornerRadius: 12))
                .shadow(color: .black.opacity(0.05), radius: 5, y: 2)
            }
            .padding()
        }
        .background(Color.backgroundGray)
        .navigationTitle("Dashboard")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button { authVM.logout() } label: {
                    Image(systemName: "rectangle.portrait.and.arrow.right")
                        .foregroundStyle(.red)
                }
            }
        }
        .task { await loadData() }
        .refreshable { await loadData() }
        .overlay {
            if isLoading {
                ProgressView()
            }
        }
    }

    private func loadData() async {
        isLoading = true
        async let t = TeamsService.getAll()
        async let p = PlayersService.getAll()
        async let m = MatchesService.getAll()
        async let tr = TournamentsService.getAll()
        teams = (try? await t) ?? []
        players = (try? await p) ?? []
        matches = (try? await m) ?? []
        tournaments = (try? await tr) ?? []
        // Load standings for first active tournament
        if let activeTournament = tournaments.first(where: { $0.status == "ACTIVE" }) ?? tournaments.first {
            standings = (try? await TournamentsService.getStandings(tournamentId: activeTournament.id)) ?? []
        }
        isLoading = false
    }
}

struct StatCardView: View {
    let title: String
    let value: String
    let icon: String
    let color: Color

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.title2)
                .foregroundStyle(.white)
                .frame(width: 44, height: 44)
                .background(color)
                .clipShape(RoundedRectangle(cornerRadius: 10))

            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Text(value)
                    .font(.title2.bold())
            }
            Spacer()
        }
        .padding(14)
        .background(.white)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .shadow(color: .black.opacity(0.05), radius: 5, y: 2)
    }
}
