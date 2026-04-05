import SwiftUI

struct MatchesListView: View {
    @State private var viewModel = MatchesViewModel()

    private let statusColors: [String: Color] = [
        "SCHEDULED": .orange,
        "LIVE": .red,
        "FINISHED": .green,
        "POSTPONED": .gray,
        "CANCELLED": .red,
    ]

    var body: some View {
        Group {
            if viewModel.isLoading && viewModel.matches.isEmpty {
                ProgressView("Cargando partidos...")
            } else if viewModel.matches.isEmpty {
                ContentUnavailableView(
                    "Sin Partidos",
                    systemImage: "sportscourt",
                    description: Text("No hay partidos registrados")
                )
            } else {
                List {
                    ForEach(viewModel.matchesByDay, id: \.0) { matchday, dayMatches in
                        Section {
                            ForEach(dayMatches) { match in
                                MatchRowView(match: match, statusColors: statusColors)
                            }
                        } header: {
                            Text(matchday > 0 ? "Jornada \(matchday)" : "Sin jornada")
                                .font(.headline)
                                .foregroundStyle(.primary)
                                .textCase(nil)
                        }
                    }
                }
            }
        }
        .navigationTitle("Partidos")
        .task { await viewModel.fetchMatches() }
        .refreshable { await viewModel.fetchMatches() }
    }
}

struct MatchRowView: View {
    let match: Match
    let statusColors: [String: Color]

    var body: some View {
        VStack(spacing: 8) {
            HStack {
                // Home
                VStack(alignment: .trailing, spacing: 2) {
                    Text(match.homeTeamName ?? match.homeTeamId.prefix(8).description)
                        .font(.subheadline.weight(.medium))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .trailing)
                }

                // Score
                HStack(spacing: 6) {
                    Text("\(match.homeScore)")
                        .font(.title2.bold())
                    Text("-")
                        .font(.title3)
                        .foregroundStyle(.secondary)
                    Text("\(match.awayScore)")
                        .font(.title2.bold())
                }
                .frame(width: 80)

                // Away
                VStack(alignment: .leading, spacing: 2) {
                    Text(match.awayTeamName ?? match.awayTeamId.prefix(8).description)
                        .font(.subheadline.weight(.medium))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }

            HStack {
                Text(match.formattedDate)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                Spacer()
                Text(match.statusLabel)
                    .font(.caption2.weight(.medium))
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background((statusColors[match.status] ?? .gray).opacity(0.15))
                    .foregroundStyle(statusColors[match.status] ?? .gray)
                    .clipShape(Capsule())
            }
        }
        .padding(.vertical, 4)
    }
}
