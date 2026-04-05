import SwiftUI

struct PlayersListView: View {
    @State private var viewModel = PlayersViewModel()
    @State private var searchText = ""

    private let positions = ["Todos", "GK", "DEF", "MID", "FWD"]
    private let posLabels = ["Todos": "Todos", "GK": "Portero", "DEF": "Defensa", "MID": "Medio", "FWD": "Delantero"]
    @State private var selectedFilter = "Todos"

    private var filtered: [Player] {
        var list = viewModel.players
        if selectedFilter != "Todos" {
            list = list.filter { $0.position == selectedFilter }
        }
        if !searchText.isEmpty {
            list = list.filter { $0.name.localizedCaseInsensitiveContains(searchText) }
        }
        return list
    }

    var body: some View {
        VStack(spacing: 0) {
            // Position Filter
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(positions, id: \.self) { pos in
                        Button {
                            selectedFilter = pos
                        } label: {
                            Text(posLabels[pos] ?? pos)
                                .font(.caption.weight(.medium))
                                .padding(.horizontal, 14)
                                .padding(.vertical, 8)
                                .background(selectedFilter == pos ? Color.primaryGreen : Color.gray.opacity(0.1))
                                .foregroundStyle(selectedFilter == pos ? .white : .primary)
                                .clipShape(Capsule())
                        }
                    }
                }
                .padding(.horizontal)
                .padding(.vertical, 10)
            }

            if viewModel.isLoading && viewModel.players.isEmpty {
                Spacer()
                ProgressView("Cargando jugadores...")
                Spacer()
            } else if filtered.isEmpty {
                Spacer()
                ContentUnavailableView(
                    "Sin Jugadores",
                    systemImage: "person.slash",
                    description: Text("No hay jugadores registrados")
                )
                Spacer()
            } else {
                List(filtered) { player in
                    HStack(spacing: 12) {
                        Text("\(player.jerseyNumber ?? 0)")
                            .font(.headline.monospaced())
                            .frame(width: 36, height: 36)
                            .background(.gray.opacity(0.1))
                            .clipShape(Circle())

                        VStack(alignment: .leading, spacing: 2) {
                            Text(player.name)
                                .font(.body.weight(.medium))
                            Text(player.positionLabel)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }

                        Spacer()

                        if player.isActive == true {
                            Circle().fill(.green).frame(width: 8, height: 8)
                        }
                    }
                    .padding(.vertical, 2)
                }
            }
        }
        .navigationTitle("Jugadores")
        .searchable(text: $searchText, prompt: "Buscar jugador")
        .task { await viewModel.fetchPlayers() }
        .refreshable { await viewModel.fetchPlayers() }
    }
}
