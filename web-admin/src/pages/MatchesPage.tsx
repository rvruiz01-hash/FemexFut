import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { matchesApi, tournamentsApi, teamsApi } from '../services/api'
import { Swords, Plus, Pencil, Trash2 } from 'lucide-react'

interface Match {
  id: string
  homeTeamId: string
  awayTeamId: string
  homeTeamName: string | null
  awayTeamName: string | null
  homeScore: number
  awayScore: number
  matchDate: string
  status: string
  matchday: number | null
}

interface Tournament {
  id: string
  name: string
}

interface Team {
  id: string
  name: string
}

const statusLabels: Record<string, string> = {
  SCHEDULED: 'Programado', LIVE: 'En vivo', FINISHED: 'Finalizado',
  POSTPONED: 'Pospuesto', CANCELLED: 'Cancelado',
}

const statusColors: Record<string, string> = {
  SCHEDULED: 'bg-yellow-100 text-yellow-800',
  LIVE: 'bg-red-100 text-red-800',
  FINISHED: 'bg-green-100 text-green-800',
  POSTPONED: 'bg-gray-100 text-gray-800',
  CANCELLED: 'bg-red-100 text-red-800',
}

const allStatuses = ['SCHEDULED', 'LIVE', 'FINISHED', 'POSTPONED', 'CANCELLED']

export default function MatchesPage() {
  const queryClient = useQueryClient()
  const [showModal, setShowModal] = useState(false)
  const [editMatch, setEditMatch] = useState<Match | null>(null)
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)

  const { data, isLoading } = useQuery({
    queryKey: ['matches'],
    queryFn: () => matchesApi.getAll(),
  })

  const { data: tournamentsData } = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => tournamentsApi.getAll(),
    enabled: showModal,
  })

  const { data: teamsData } = useQuery({
    queryKey: ['teams'],
    queryFn: () => teamsApi.getAll(),
    enabled: showModal,
  })

  const createMutation = useMutation({
    mutationFn: matchesApi.create,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['matches'] })
      setShowModal(false)
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, d }: { id: string; d: { matchDate?: string; matchday?: number; status?: string; homeScore?: number; awayScore?: number } }) =>
      matchesApi.update(id, d),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['matches'] })
      setEditMatch(null)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => matchesApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['matches'] })
      setDeleteConfirmId(null)
    },
  })

  const matches: Match[] = data?.data?.data ?? []
  const tournaments: Tournament[] = tournamentsData?.data?.data ?? []
  const teams: Team[] = teamsData?.data?.data ?? []

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-gray-900">Partidos</h1>
        <button
          onClick={() => setShowModal(true)}
          className="flex items-center gap-2 bg-green-600 text-white px-4 py-2 rounded-lg hover:bg-green-700 transition-colors"
        >
          <Plus size={18} />
          Nuevo partido
        </button>
      </div>

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando partidos...</div>
      ) : matches.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Swords size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay partidos registrados</p>
          <p className="text-sm text-gray-400 mt-1">Hacé clic en "Nuevo partido" para agregar uno</p>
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
                    <span className="font-medium text-gray-900 text-right flex-1">
                      {match.homeTeamName ?? match.homeTeamId.substring(0, 8)}
                    </span>
                    <div className="flex items-center gap-2 bg-gray-100 px-4 py-2 rounded-lg min-w-[80px] justify-center">
                      <span className="font-bold text-lg">{match.homeScore}</span>
                      <span className="text-gray-400">-</span>
                      <span className="font-bold text-lg">{match.awayScore}</span>
                    </div>
                    <span className="font-medium text-gray-900 flex-1">
                      {match.awayTeamName ?? match.awayTeamId.substring(0, 8)}
                    </span>
                  </div>
                </div>
                <div className="flex items-center gap-2 ml-4 flex-shrink-0">
                  <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${statusColors[match.status] ?? 'bg-gray-100'}`}>
                    {statusLabels[match.status] ?? match.status}
                  </span>
                  <button onClick={() => setEditMatch(match)}
                    className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg transition-colors">
                    <Pencil size={15} />
                  </button>
                  <button onClick={() => setDeleteConfirmId(match.id)}
                    className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors">
                    <Trash2 size={15} />
                  </button>
                </div>
              </div>
              <p className="text-xs text-gray-400 text-center mt-2">
                {new Date(match.matchDate).toLocaleDateString('es-MX', {
                  weekday: 'short', day: 'numeric', month: 'short',
                  hour: '2-digit', minute: '2-digit'
                })}
              </p>
            </div>
          ))}
        </div>
      )}

      {showModal && (
        <CreateMatchModal
          tournaments={tournaments}
          teams={teams}
          onClose={() => setShowModal(false)}
          onSubmit={(d) => createMutation.mutate(d)}
          isLoading={createMutation.isPending}
          error={createMutation.error ? 'Error al crear el partido' : null}
        />
      )}

      {editMatch && (
        <EditMatchModal
          match={editMatch}
          onClose={() => setEditMatch(null)}
          onSubmit={(d) => updateMutation.mutate({ id: editMatch.id, d })}
          isLoading={updateMutation.isPending}
          error={updateMutation.error ? 'Error al actualizar el partido' : null}
        />
      )}

      {deleteConfirmId && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-sm p-6">
            <h2 className="text-lg font-semibold mb-2">¿Eliminar partido?</h2>
            <p className="text-gray-500 text-sm mb-6">Esta acción no se puede deshacer.</p>
            <div className="flex gap-3">
              <button onClick={() => setDeleteConfirmId(null)}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">Cancelar</button>
              <button onClick={() => deleteMutation.mutate(deleteConfirmId)} disabled={deleteMutation.isPending}
                className="flex-1 bg-red-600 text-white py-2 rounded-lg hover:bg-red-700 disabled:opacity-50 text-sm font-medium">
                {deleteMutation.isPending ? 'Eliminando...' : 'Eliminar'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function EditMatchModal({ match, onClose, onSubmit, isLoading, error }: {
  match: Match
  onClose: () => void
  onSubmit: (d: { matchDate?: string; matchday?: number; status?: string; homeScore?: number; awayScore?: number }) => void
  isLoading: boolean
  error: string | null
}) {
  const existingDate = match.matchDate.substring(0, 10)
  const existingTime = match.matchDate.length >= 16 ? match.matchDate.substring(11, 16) : '15:00'

  const [date, setDate] = useState(existingDate)
  const [time, setTime] = useState(existingTime)
  const [matchday, setMatchday] = useState(match.matchday?.toString() ?? '')
  const [status, setStatus] = useState(match.status)
  const [homeScore, setHomeScore] = useState(match.homeScore.toString())
  const [awayScore, setAwayScore] = useState(match.awayScore.toString())

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    onSubmit({
      matchDate: `${date}T${time}:00Z`,
      matchday: matchday ? parseInt(matchday) : undefined,
      status,
      homeScore: parseInt(homeScore) || 0,
      awayScore: parseInt(awayScore) || 0,
    })
  }

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-md">
        <div className="flex items-center justify-between p-6 border-b">
          <h2 className="text-lg font-semibold text-gray-900">Editar Partido</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600 text-2xl leading-none">&times;</button>
        </div>
        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          {error && <div className="bg-red-50 text-red-700 text-sm p-3 rounded-lg">{error}</div>}

          <p className="text-sm font-medium text-gray-700">
            {match.homeTeamName ?? match.homeTeamId.substring(0, 8)} vs {match.awayTeamName ?? match.awayTeamId.substring(0, 8)}
          </p>

          <div className="flex gap-3">
            <div className="flex-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">Fecha</label>
              <input type="date" value={date} onChange={e => setDate(e.target.value)} required
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
            </div>
            <div className="w-28">
              <label className="block text-sm font-medium text-gray-700 mb-1">Hora</label>
              <input type="time" value={time} onChange={e => setTime(e.target.value)}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
            </div>
          </div>

          <div className="flex gap-3">
            <div className="flex-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">Goles local</label>
              <input type="number" value={homeScore} onChange={e => setHomeScore(e.target.value)} min="0"
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
            </div>
            <div className="flex-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">Goles visitante</label>
              <input type="number" value={awayScore} onChange={e => setAwayScore(e.target.value)} min="0"
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
            </div>
            <div className="w-24">
              <label className="block text-sm font-medium text-gray-700 mb-1">Jornada</label>
              <input type="number" value={matchday} onChange={e => setMatchday(e.target.value)} min="1"
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
            </div>
          </div>

          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Estado</label>
            <select value={status} onChange={e => setStatus(e.target.value)}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {allStatuses.map(s => <option key={s} value={s}>{statusLabels[s]}</option>)}
            </select>
          </div>

          <div className="flex gap-3 pt-2">
            <button type="button" onClick={onClose}
              className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">Cancelar</button>
            <button type="submit" disabled={isLoading}
              className="flex-1 bg-green-600 text-white py-2 rounded-lg hover:bg-green-700 disabled:opacity-50 text-sm font-medium">
              {isLoading ? 'Guardando...' : 'Guardar'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}

function CreateMatchModal({ tournaments, teams, onClose, onSubmit, isLoading, error }: {
  tournaments: Tournament[]
  teams: Team[]
  onClose: () => void
  onSubmit: (data: { tournamentId: string; homeTeamId: string; awayTeamId: string; matchDate: string; matchday?: number }) => void
  isLoading: boolean
  error: string | null
}) {
  const [tournamentId, setTournamentId] = useState(tournaments[0]?.id ?? '')
  const [homeTeamId, setHomeTeamId] = useState('')
  const [awayTeamId, setAwayTeamId] = useState('')
  const [date, setDate] = useState('')
  const [time, setTime] = useState('15:00')
  const [matchday, setMatchday] = useState('')

  const isValid = tournamentId && homeTeamId && awayTeamId && homeTeamId !== awayTeamId && date

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    onSubmit({ tournamentId, homeTeamId, awayTeamId, matchDate: `${date}T${time}:00Z`, matchday: matchday ? parseInt(matchday) : undefined })
  }

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-md">
        <div className="flex items-center justify-between p-6 border-b">
          <h2 className="text-lg font-semibold text-gray-900">Nuevo Partido</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600 text-2xl leading-none">&times;</button>
        </div>
        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          {error && <div className="bg-red-50 text-red-700 text-sm p-3 rounded-lg">{error}</div>}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Torneo</label>
            <select value={tournamentId} onChange={e => setTournamentId(e.target.value)} required
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              <option value="">Seleccioná un torneo</option>
              {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Equipo local</label>
            <select value={homeTeamId} onChange={e => setHomeTeamId(e.target.value)} required
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              <option value="">Seleccioná equipo local</option>
              {teams.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Equipo visitante</label>
            <select value={awayTeamId} onChange={e => setAwayTeamId(e.target.value)} required
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              <option value="">Seleccioná equipo visitante</option>
              {teams.filter(t => t.id !== homeTeamId).map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
            </select>
          </div>
          <div className="flex gap-3">
            <div className="flex-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">Fecha</label>
              <input type="date" value={date} onChange={e => setDate(e.target.value)} required
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
            </div>
            <div className="w-28">
              <label className="block text-sm font-medium text-gray-700 mb-1">Hora</label>
              <input type="time" value={time} onChange={e => setTime(e.target.value)}
                className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
            </div>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Jornada (opcional)</label>
            <input type="number" value={matchday} onChange={e => setMatchday(e.target.value)} min="1" placeholder="ej: 1"
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
          </div>
          <div className="flex gap-3 pt-2">
            <button type="button" onClick={onClose}
              className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">Cancelar</button>
            <button type="submit" disabled={!isValid || isLoading}
              className="flex-1 bg-green-600 text-white py-2 rounded-lg hover:bg-green-700 disabled:opacity-50 text-sm font-medium">
              {isLoading ? 'Creando...' : 'Crear partido'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
