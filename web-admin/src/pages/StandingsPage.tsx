import { useQuery } from '@tanstack/react-query'
import { tournamentsApi } from '../services/api'
import { useState } from 'react'
import { Trophy } from 'lucide-react'

interface Standing {
  teamId: string
  teamName: string
  played: number
  won: number
  drawn: number
  lost: number
  goalsFor: number
  goalsAgainst: number
  goalDifference: number
  points: number
  position: number
}

interface Tournament {
  id: string
  name: string
  status: string
}

export default function StandingsPage() {
  const [selectedTournament, setSelectedTournament] = useState<string | null>(null)

  const { data: tournaments } = useQuery({
    queryKey: ['tournaments'],
    queryFn: async () => {
      const res = await tournamentsApi.getAll()
      return res.data.data as Tournament[]
    },
  })

  const { data: standings, isLoading } = useQuery({
    queryKey: ['standings', selectedTournament],
    queryFn: async () => {
      if (!selectedTournament) return []
      const res = await tournamentsApi.getStandings(selectedTournament)
      return res.data.data as Standing[]
    },
    enabled: !!selectedTournament,
  })

  // Handle case when tournaments is not an array
  const tournamentList = Array.isArray(tournaments) ? tournaments : []
  const activeTournaments = tournamentList.filter(t => t.status === 'ACTIVE' || t.status === 'FINISHED')

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <div className="flex items-center gap-3">
          <Trophy className="text-primary-600" size={28} />
          <h1 className="text-2xl font-bold text-gray-800">Tabla de Posiciones</h1>
        </div>

        {activeTournaments.length > 0 && (
          <select
            className="border border-gray-300 rounded-lg px-4 py-2 text-sm focus:ring-2 focus:ring-primary-500 focus:border-primary-500"
            value={selectedTournament || ''}
            onChange={(e) => setSelectedTournament(e.target.value || null)}
          >
            <option value="">Selecciona un torneo</option>
            {activeTournaments.map(t => (
              <option key={t.id} value={t.id}>{t.name}</option>
            ))}
          </select>
        )}
      </div>

      {!selectedTournament ? (
        <div className="text-center py-16 text-gray-400">
          <Trophy size={48} className="mx-auto mb-4 opacity-30" />
          <p>Selecciona un torneo para ver la tabla de posiciones</p>
        </div>
      ) : isLoading ? (
        <div className="text-center py-16">
          <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-primary-600 mx-auto"></div>
        </div>
      ) : standings && standings.length > 0 ? (
        <div className="bg-white rounded-xl shadow-sm overflow-hidden">
          <table className="w-full">
            <thead>
              <tr className="bg-gray-50 text-xs font-semibold text-gray-500 uppercase">
                <th className="py-3 px-4 text-center w-10">#</th>
                <th className="py-3 px-4 text-left">Equipo</th>
                <th className="py-3 px-3 text-center">PJ</th>
                <th className="py-3 px-3 text-center">PG</th>
                <th className="py-3 px-3 text-center">PE</th>
                <th className="py-3 px-3 text-center">PP</th>
                <th className="py-3 px-3 text-center">GF</th>
                <th className="py-3 px-3 text-center">GC</th>
                <th className="py-3 px-3 text-center">DG</th>
                <th className="py-3 px-4 text-center font-bold text-primary-600">PTS</th>
              </tr>
            </thead>
            <tbody>
              {standings.map((row, idx) => (
                <tr
                  key={row.teamId}
                  className={`border-t border-gray-100 hover:bg-gray-50 transition-colors ${
                    idx < 2 ? 'bg-green-50/50' : idx < 4 ? 'bg-blue-50/30' : ''
                  }`}
                >
                  <td className="py-3 px-4 text-center font-bold text-sm">{row.position}</td>
                  <td className="py-3 px-4 font-medium text-sm">{row.teamName}</td>
                  <td className="py-3 px-3 text-center text-sm text-gray-600">{row.played}</td>
                  <td className="py-3 px-3 text-center text-sm text-gray-600">{row.won}</td>
                  <td className="py-3 px-3 text-center text-sm text-gray-600">{row.drawn}</td>
                  <td className="py-3 px-3 text-center text-sm text-gray-600">{row.lost}</td>
                  <td className="py-3 px-3 text-center text-sm text-gray-600">{row.goalsFor}</td>
                  <td className="py-3 px-3 text-center text-sm text-gray-600">{row.goalsAgainst}</td>
                  <td className={`py-3 px-3 text-center text-sm font-medium ${
                    row.goalDifference > 0 ? 'text-green-600' :
                    row.goalDifference < 0 ? 'text-red-500' : 'text-gray-400'
                  }`}>
                    {row.goalDifference > 0 ? `+${row.goalDifference}` : row.goalDifference}
                  </td>
                  <td className="py-3 px-4 text-center font-bold text-primary-700 text-sm">
                    {row.points}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <div className="text-center py-16 text-gray-400">
          <p>No hay datos de clasificacion para este torneo</p>
          <p className="text-sm mt-2">Los resultados apareceran cuando se finalicen partidos</p>
        </div>
      )}
    </div>
  )
}
