import { useParams, Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { teamsApi, playersApi } from '../services/api'
import { ArrowLeft, Shield, Users } from 'lucide-react'
import type { Team, Player } from '../types'

const positionLabel: Record<string, string> = {
  GK: 'Portero',
  DEF: 'Defensa',
  MID: 'Mediocampista',
  FWD: 'Delantero',
}

const positionColor: Record<string, string> = {
  GK: 'bg-yellow-100 text-yellow-800',
  DEF: 'bg-blue-100 text-blue-800',
  MID: 'bg-green-100 text-green-800',
  FWD: 'bg-red-100 text-red-800',
}

export default function TeamDetailPage() {
  const { id } = useParams<{ id: string }>()

  const { data: teamData, isLoading: teamLoading } = useQuery({
    queryKey: ['team', id],
    queryFn: () => teamsApi.getById(id!),
    enabled: !!id,
  })

  const { data: playersData, isLoading: playersLoading } = useQuery({
    queryKey: ['teamPlayers', id],
    queryFn: () => playersApi.getByTeam(id!),
    enabled: !!id,
  })

  const team: Team | null = teamData?.data?.data ?? null
  const players: Player[] = playersData?.data?.data ?? []

  const isLoading = teamLoading || playersLoading

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-20">
        <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-primary-600" />
      </div>
    )
  }

  if (!team) {
    return (
      <div className="text-center py-20">
        <p className="text-gray-500">Equipo no encontrado</p>
        <Link to="/teams" className="text-primary-600 hover:underline mt-2 inline-block">
          Volver a Equipos
        </Link>
      </div>
    )
  }

  const grouped = {
    GK: players.filter((p) => p.position === 'GK'),
    DEF: players.filter((p) => p.position === 'DEF'),
    MID: players.filter((p) => p.position === 'MID'),
    FWD: players.filter((p) => p.position === 'FWD'),
  }

  return (
    <div>
      <Link
        to="/teams"
        className="inline-flex items-center gap-1 text-sm text-gray-500 hover:text-gray-700 mb-6"
      >
        <ArrowLeft size={16} />
        Volver a Equipos
      </Link>

      <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
        <div className="flex items-center gap-4">
          <div
            className="w-16 h-16 rounded-full flex items-center justify-center"
            style={{ backgroundColor: team.colors?.primary || '#4CAF50' }}
          >
            <Shield size={32} className="text-white" />
          </div>
          <div>
            <h1 className="text-2xl font-bold text-gray-900">{team.name}</h1>
            <div className="flex items-center gap-3 mt-1">
              {team.shortName && (
                <span className="text-sm text-gray-500">{team.shortName}</span>
              )}
              <span className="text-sm text-gray-400">
                {players.length} jugadores
              </span>
            </div>
          </div>
        </div>
      </div>

      <div className="flex items-center gap-2 mb-4">
        <Users size={20} className="text-gray-600" />
        <h2 className="text-lg font-semibold text-gray-800">Plantilla</h2>
      </div>

      {players.length === 0 ? (
        <div className="bg-white rounded-xl shadow-sm p-12 text-center">
          <Users size={40} className="mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500">No hay jugadores registrados en este equipo</p>
        </div>
      ) : (
        <div className="space-y-6">
          {Object.entries(grouped).map(([pos, list]) =>
            list.length > 0 ? (
              <div key={pos}>
                <h3 className="text-sm font-medium text-gray-500 uppercase mb-2">
                  {positionLabel[pos]} ({list.length})
                </h3>
                <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
                  {list.map((player) => (
                    <div
                      key={player.id}
                      className="bg-white rounded-lg shadow-sm p-4 flex items-center gap-3 hover:shadow-md transition-shadow"
                    >
                      <div className="w-10 h-10 bg-gray-100 rounded-full flex items-center justify-center text-sm font-bold text-gray-600">
                        {player.jerseyNumber ?? '-'}
                      </div>
                      <div className="flex-1 min-w-0">
                        <p className="font-medium text-gray-900 truncate">{player.name}</p>
                        <span
                          className={`inline-flex px-2 py-0.5 text-xs font-medium rounded-full ${positionColor[player.position]}`}
                        >
                          {positionLabel[player.position]}
                        </span>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            ) : null
          )}
        </div>
      )}
    </div>
  )
}
