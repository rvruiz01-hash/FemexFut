import SwiftUI

struct TeamDetailView: View {
    let teamId: String
    @State private var team: Team?
    @State private var players: [Player] = []
    @State private var isLoading = true

    private var grouped: [(String, [Player])] {
        let order = ["GK", "DEF", "MID", "FWD"]
        let dict = Dictionary(grouping: players) { $0.position }
        return order.compactMap { pos in
            guard let list = dict[pos], !list.isEmpty else { return nil }
            return (pos, list)
        }
    }

    private let positionLabels: [String: String] = [
        "GK": "Porteros", "DEF": "Defensas", "MID": "Mediocampistas", "FWD": "Delanteros"
    ]

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                // Team Header
                if let team = team {
                    HStack(spacing: 16) {
                        Circle()
                            .fill(Color(hex: team.colors?.primary ?? "#4CAF50"))
                            .frame(width: 64, height: 64)
                            .overlay {
                                Image(systemName: "shield.fill")
                                    .foregroundStyle(.white)
                                    .font(.title)
                            }

                        VStack(alignment: .leading, spacing: 4) {
                            Text(team.name)
                                .font(.title2.bold())
                            HStack(spacing: 12) {
                                if let short = team.shortName {
                                    Text(short)
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                }
                                Text("\(players.count) jugadores")
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        Spacer()
                    }
                    .padding()
                    .background(.white)
                    .clipShape(RoundedRectangle(cornerRadius: 16))
                    .shadow(color: .black.opacity(0.05), radius: 5, y: 2)
                }

                // Player Roster
                if players.isEmpty && !isLoading {
                    ContentUnavailableView(
                        "Sin Jugadores",
                        systemImage: "person.slash",
                        description: Text("No hay jugadores en este equipo")
                    )
                } else {
                    ForEach(grouped, id: \.0) { position, posPlayers in
                        VStack(alignment: .leading, spacing: 8) {
                            Text(positionLabels[position] ?? position)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.secondary)
                                .textCase(.uppercase)

                            ForEach(posPlayers) { player in
                                HStack(spacing: 12) {
                                    Text("\(player.jerseyNumber ?? 0)")
                                        .font(.headline.monospaced())
                                        .frame(width: 36, height: 36)
                                        .background(.gray.opacity(0.1))
                                        .clipShape(Circle())

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(player.name)
                                            .font(.subheadline.weight(.medium))
                                        Text(player.positionLabel)
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }

                                    Spacer()

                                    if player.isActive == true {
                                        Text("Activo")
                                            .font(.caption2.weight(.medium))
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 4)
                                            .background(.green.opacity(0.15))
                                            .foregroundStyle(.green)
                                            .clipShape(Capsule())
                                    }
                                }
                                .padding(12)
                                .background(.white)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                        }
                    }
                }
            }
            .padding()
        }
        .background(Color.backgroundGray)
        .navigationTitle(team?.name ?? "Equipo")
        .navigationBarTitleDisplayMode(.inline)
        .task { await loadData() }
        .refreshable { await loadData() }
        .overlay {
            if isLoading { ProgressView() }
        }
    }

    private func loadData() async {
        isLoading = true
        async let t = TeamsService.getById(teamId)
        async let p = TeamsService.getPlayers(teamId: teamId)
        team = try? await t
        players = (try? await p) ?? []
        isLoading = false
    }
}
