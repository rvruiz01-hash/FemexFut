import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { tournamentsApi } from '../services/api'
import { Trophy, Calendar, BarChart3 } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useState } from 'react'

interface Tournament {
  id: string
  name: string
  format: string
  status: string
  startDate: string | null
  endDate: string | null
}

const statusColors: Record<string, string> = {
  DRAFT: 'bg-gray-100 text-gray-800',
  ACTIVE: 'bg-green-100 text-green-800',
  FINISHED: 'bg-blue-100 text-blue-800',
  CANCELLED: 'bg-red-100 text-red-800',
}

const statusLabels: Record<string, string> = {
  DRAFT: 'Borrador', ACTIVE: 'Activo', FINISHED: 'Finalizado', CANCELLED: 'Cancelado',
}

const formatLabels: Record<string, string> = {
  LEAGUE: 'Liga', KNOCKOUT: 'Eliminatoria', GROUP_STAGE: 'Fase de Grupos',
}

export default function TournamentsPage() {
  const queryClient = useQueryClient()
  const [generatingId, setGeneratingId] = useState<string | null>(null)

  const { data, isLoading } = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => tournamentsApi.getAll(),
  })

  const generateMutation = useMutation({
    mutationFn: (tournamentId: string) => tournamentsApi.generateFixtures(tournamentId, true),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['tournaments'] })
      queryClient.invalidateQueries({ queryKey: ['matches'] })
      setGeneratingId(null)
    },
    onError: () => setGeneratingId(null),
  })

  const tournaments: Tournament[] = data?.data?.data ?? []

  return (
    <div>
      <h1 className="text-2xl font-bold text-gray-900 mb-6">Torneos</h1>

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando torneos...</div>
      ) : tournaments.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Trophy size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay torneos registrados</p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {tournaments.map((t) => (
            <div key={t.id} className="bg-white rounded-xl shadow-sm p-6">
              <div className="flex items-center justify-between mb-3">
                <h3 className="font-semibold text-gray-900 text-lg">{t.name}</h3>
                <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${statusColors[t.status] ?? 'bg-gray-100'}`}>
                  {statusLabels[t.status] ?? t.status}
                </span>
              </div>
              <p className="text-sm text-gray-500 mb-2">Formato: {formatLabels[t.format] ?? t.format}</p>
              {t.startDate && (
                <p className="text-sm text-gray-400 mb-3">Inicio: {t.startDate}</p>
              )}

              {/* Action buttons */}
              <div className="flex gap-2 mt-4 pt-4 border-t border-gray-100">
                {t.status === 'DRAFT' && (
                  <button
                    onClick={() => {
                      setGeneratingId(t.id)
                      generateMutation.mutate(t.id)
                    }}
                    disabled={generatingId === t.id}
                    className="flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-white bg-primary-600 rounded-lg hover:bg-primary-700 disabled:opacity-50 transition-colors"
                  >
                    <Calendar size={14} />
                    {generatingId === t.id ? 'Generando...' : 'Generar Jornadas'}
                  </button>
                )}
                {(t.status === 'ACTIVE' || t.status === 'FINISHED') && (
                  <Link
                    to="/standings"
                    className="flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-primary-700 bg-primary-50 rounded-lg hover:bg-primary-100 transition-colors"
                  >
                    <BarChart3 size={14} />
                    Ver Posiciones
                  </Link>
                )}
                <Link
                  to={`/matches?tournamentId=${t.id}`}
                  className="flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-gray-600 bg-gray-100 rounded-lg hover:bg-gray-200 transition-colors"
                >
                  Ver Partidos
                </Link>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
