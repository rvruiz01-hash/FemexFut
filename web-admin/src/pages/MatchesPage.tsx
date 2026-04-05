import { useQuery } from '@tanstack/react-query'
import { matchesApi } from '../services/api'
import { Swords } from 'lucide-react'

interface Match {
  id: string
  homeTeamId: string
  awayTeamId: string
  homeScore: number
  awayScore: number
  matchDate: string
  status: string
  matchday: number | null
}

const statusLabels: Record<string, string> = {
  SCHEDULED: 'Programado', LIVE: 'En vivo', FINISHED: 'Finalizado', POSTPONED: 'Pospuesto', CANCELLED: 'Cancelado',
}

const statusColors: Record<string, string> = {
  SCHEDULED: 'bg-yellow-100 text-yellow-800',
  LIVE: 'bg-red-100 text-red-800',
  FINISHED: 'bg-green-100 text-green-800',
  POSTPONED: 'bg-gray-100 text-gray-800',
  CANCELLED: 'bg-red-100 text-red-800',
}

export default function MatchesPage() {
  const { data, isLoading } = useQuery({
    queryKey: ['matches'],
    queryFn: () => matchesApi.getAll(),
  })

  const matches: Match[] = data?.data?.data ?? []

  return (
    <div>
      <h1 className="text-2xl font-bold text-gray-900 mb-6">Partidos</h1>

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando partidos...</div>
      ) : matches.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Swords size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay partidos registrados</p>
        </div>
      ) : (
        <div className="space-y-3">
          {matches.map((match) => (
            <div key={match.id} className="bg-white rounded-xl shadow-sm p-5">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-6 flex-1">
                  {match.matchday && (
                    <span className="text-xs font-medium text-gray-400">J{match.matchday}</span>
                  )}
                  <div className="flex items-center gap-4 flex-1 justify-center">
                    <span className="font-medium text-gray-900 text-right flex-1">{match.homeTeamId.substring(0, 8)}</span>
                    <div className="flex items-center gap-2 bg-gray-100 px-4 py-2 rounded-lg min-w-[80px] justify-center">
                      <span className="font-bold text-lg">{match.homeScore}</span>
                      <span className="text-gray-400">-</span>
                      <span className="font-bold text-lg">{match.awayScore}</span>
                    </div>
                    <span className="font-medium text-gray-900 flex-1">{match.awayTeamId.substring(0, 8)}</span>
                  </div>
                </div>
                <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ml-4 ${statusColors[match.status] ?? 'bg-gray-100'}`}>
                  {statusLabels[match.status] ?? match.status}
                </span>
              </div>
              <p className="text-xs text-gray-400 text-center mt-2">
                {new Date(match.matchDate).toLocaleDateString('es-MX', { weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })}
              </p>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
