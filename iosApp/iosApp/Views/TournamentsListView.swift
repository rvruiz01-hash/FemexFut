import SwiftUI

struct TournamentsListView: View {
    @State private var viewModel = TournamentsViewModel()

    private let statusColors: [String: Color] = [
        "DRAFT": .gray,
        "ACTIVE": .green,
        "FINISHED": .blue,
        "CANCELLED": .red,
    ]

    var body: some View {
        Group {
            if viewModel.isLoading && viewModel.tournaments.isEmpty {
                ProgressView("Cargando torneos...")
            } else if viewModel.tournaments.isEmpty {
                ContentUnavailableView(
                    "Sin Torneos",
                    systemImage: "trophy.fill",
                    description: Text("No hay torneos registrados")
                )
            } else {
                List(viewModel.tournaments) { tournament in
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text(tournament.name)
                                .font(.body.weight(.semibold))
                            Spacer()
                            Text(tournament.statusLabel)
                                .font(.caption.weight(.medium))
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background((statusColors[tournament.status ?? ""] ?? .gray).opacity(0.15))
                                .foregroundStyle(statusColors[tournament.status ?? ""] ?? .gray)
                                .clipShape(Capsule())
                        }

                        HStack(spacing: 16) {
                            Label(tournament.formatLabel, systemImage: "list.bullet")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            if let date = tournament.startDate {
                                Label(date, systemImage: "calendar")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
        }
        .navigationTitle("Torneos")
        .task { await viewModel.fetchTournaments() }
        .refreshable { await viewModel.fetchTournaments() }
    }
}
