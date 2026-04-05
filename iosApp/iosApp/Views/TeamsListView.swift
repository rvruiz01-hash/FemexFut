import SwiftUI

struct TeamsListView: View {
    @State private var viewModel = TeamsViewModel()
    @State private var searchText = ""

    var filteredTeams: [Team] {
        if searchText.isEmpty { return viewModel.teams }
        return viewModel.teams.filter {
            $0.name.localizedCaseInsensitiveContains(searchText) ||
            ($0.shortName?.localizedCaseInsensitiveContains(searchText) ?? false)
        }
    }

    var body: some View {
        Group {
            if viewModel.isLoading && viewModel.teams.isEmpty {
                ProgressView("Cargando equipos...")
            } else if viewModel.teams.isEmpty {
                ContentUnavailableView(
                    "Sin Equipos",
                    systemImage: "shield.slash",
                    description: Text("No hay equipos registrados")
                )
            } else {
                List(filteredTeams) { team in
                    NavigationLink(value: team.id) {
                        HStack(spacing: 14) {
                            Circle()
                                .fill(Color(hex: team.colors?.primary ?? "#4CAF50"))
                                .frame(width: 40, height: 40)
                                .overlay {
                                    Image(systemName: "shield.fill")
                                        .foregroundStyle(.white)
                                        .font(.title3)
                                }

                            VStack(alignment: .leading, spacing: 2) {
                                Text(team.name)
                                    .font(.body.weight(.medium))
                                if let short = team.shortName {
                                    Text(short)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                            }

                            Spacer()

                            if team.isActive == true {
                                Circle()
                                    .fill(.green)
                                    .frame(width: 8, height: 8)
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
                .searchable(text: $searchText, prompt: "Buscar equipo")
            }
        }
        .navigationTitle("Equipos")
        .navigationDestination(for: String.self) { teamId in
            TeamDetailView(teamId: teamId)
        }
        .task { await viewModel.fetchTeams() }
        .refreshable { await viewModel.fetchTeams() }
    }
}
