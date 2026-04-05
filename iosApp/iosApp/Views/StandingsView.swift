import SwiftUI

struct StandingsView: View {
    @State private var viewModel = StandingsViewModel()

    var body: some View {
        VStack(spacing: 0) {
            // Tournament Picker
            if !viewModel.tournaments.isEmpty {
                Picker("Torneo", selection: Binding(
                    get: { viewModel.selectedTournamentId ?? "" },
                    set: { newVal in
                        viewModel.selectedTournamentId = newVal.isEmpty ? nil : newVal
                        if let id = viewModel.selectedTournamentId {
                            Task { await viewModel.fetchStandings(tournamentId: id) }
                        }
                    }
                )) {
                    Text("Selecciona torneo").tag("")
                    ForEach(viewModel.tournaments) { t in
                        Text(t.name).tag(t.id)
                    }
                }
                .pickerStyle(.menu)
                .padding(.horizontal)
                .padding(.vertical, 8)
            }

            if viewModel.isLoading {
                Spacer()
                ProgressView()
                Spacer()
            } else if viewModel.standings.isEmpty {
                Spacer()
                ContentUnavailableView(
                    "Sin Datos",
                    systemImage: "chart.bar",
                    description: Text("Selecciona un torneo para ver la tabla")
                )
                Spacer()
            } else {
                ScrollView {
                    VStack(spacing: 0) {
                        // Header
                        HStack(spacing: 0) {
                            Text("#").frame(width: 28).font(.caption2.weight(.bold))
                            Text("Equipo").frame(maxWidth: .infinity, alignment: .leading).font(.caption2.weight(.bold))
                            Group {
                                Text("PJ").frame(width: 28)
                                Text("PG").frame(width: 28)
                                Text("PE").frame(width: 28)
                                Text("PP").frame(width: 28)
                                Text("GF").frame(width: 28)
                                Text("GC").frame(width: 28)
                                Text("DG").frame(width: 30)
                                Text("PTS").frame(width: 32)
                            }
                            .font(.caption2.weight(.bold))
                        }
                        .foregroundStyle(.secondary)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 10)
                        .background(.gray.opacity(0.1))

                        // Rows
                        ForEach(Array(viewModel.standings.enumerated()), id: \.element.teamId) { idx, row in
                            HStack(spacing: 0) {
                                Text("\(row.position)")
                                    .font(.caption.bold())
                                    .foregroundStyle(idx < 2 ? .primaryGreen : .primary)
                                    .frame(width: 28)

                                Text(row.teamName)
                                    .font(.caption.weight(.medium))
                                    .lineLimit(1)
                                    .frame(maxWidth: .infinity, alignment: .leading)

                                Group {
                                    Text("\(row.played)").frame(width: 28)
                                    Text("\(row.won)").frame(width: 28)
                                    Text("\(row.drawn)").frame(width: 28)
                                    Text("\(row.lost)").frame(width: 28)
                                    Text("\(row.goalsFor)").frame(width: 28)
                                    Text("\(row.goalsAgainst)").frame(width: 28)
                                    Text(row.goalDifference > 0 ? "+\(row.goalDifference)" : "\(row.goalDifference)")
                                        .foregroundStyle(row.goalDifference > 0 ? .green : row.goalDifference < 0 ? .red : .secondary)
                                        .frame(width: 30)
                                    Text("\(row.points)")
                                        .font(.caption.bold())
                                        .foregroundStyle(.primaryGreen)
                                        .frame(width: 32)
                                }
                                .font(.caption)
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 10)
                            .background(idx < 2 ? Color.primaryGreen.opacity(0.05) : idx < 4 ? Color.blue.opacity(0.03) : .clear)

                            if idx < viewModel.standings.count - 1 {
                                Divider().padding(.leading, 12)
                            }
                        }
                    }
                    .background(.white)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .shadow(color: .black.opacity(0.05), radius: 5, y: 2)
                    .padding()
                }
            }
        }
        .background(Color.backgroundGray)
        .navigationTitle("Posiciones")
        .task { await viewModel.fetchTournaments() }
    }
}
