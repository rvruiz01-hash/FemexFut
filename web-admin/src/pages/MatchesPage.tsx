import { useMemo, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  matchesApi, tournamentsApi, teamsApi, usersApi, matchRefereesApi,
  type MatchRefereePayload, type RefereeRole,
} from '../services/api'
import { Swords, Plus, Pencil, Trash2, Trophy, ClipboardCheck, UserCog, X as XIcon, ClipboardList, FileText } from 'lucide-react'
import { useAuthStore } from '../store/authStore'
import { Link, useNavigate } from 'react-router-dom'

interface Match {
  id: string
  tournamentId: string
  homeTeamId: string
  awayTeamId: string
  homeTeamName: string | null
  awayTeamName: string | null
  homeScore: number
  awayScore: number
  matchDate: string
  status: string
  matchday: number | null
  refereeUserIds: string[]  // árbitros asignados (sólo los registrados con login)
  startersPerTeam: number | null
  substitutions: string
  periodMinutes: number
  substitutesCount: number | null
  requiresBackupGoalkeeper: boolean
  minStaffCount: number
}

interface Tournament {
  id: string
  name: string
  startersPerTeam: number | null
  substitutions: string
  periodMinutes: number
  substitutesCount: number | null
  requiresBackupGoalkeeper: boolean
  minStaffCount: number
}

// V3: opciones compartidas con TournamentsPage.
const STARTERS_OPTIONS: Array<{ value: number | null; label: string }> = [
  { value: 5, label: '5 vs 5' },
  { value: 6, label: '6 vs 6' },
  { value: 7, label: '7 vs 7' },
  { value: 8, label: '8 vs 8' },
  { value: 9, label: '9 vs 9' },
  { value: 10, label: '10 vs 10' },
  { value: 11, label: '11 vs 11' },
  { value: null, label: 'Libre' },
]
const SUBS_OPTIONS: Array<{ value: string; label: string }> = [
  { value: '1', label: '1' },
  { value: '2', label: '2' },
  { value: '3', label: '3' },
  { value: 'MORE_THAN_3', label: 'Más de 3 (sin reingreso)' },
  { value: 'UNLIMITED', label: 'Libre (con reingreso)' },
]
const PERIOD_OPTIONS: number[] = Array.from({ length: 31 }, (_, i) => 15 + i)
const SUBSTITUTES_COUNT_OPTIONS: Array<{ value: number | null; label: string }> = [
  { value: 0, label: '0' },
  ...Array.from({ length: 15 }, (_, i) => ({ value: i + 1, label: String(i + 1) })),
  { value: null, label: 'Libre' },
]
const MIN_STAFF_OPTIONS: number[] = Array.from({ length: 11 }, (_, i) => i)

interface Team {
  id: string
  name: string
  tournamentId: string
  dtUserId: string | null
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
  const navigate = useNavigate()
  const user = useAuthStore((s) => s.user)
  const userRole = user?.role
  const currentUserId = user?.id ?? ''
  const isAdmin = userRole === 'ADMIN_L1' || userRole === 'ADMIN_L2' || userRole === 'SUPER_ADMIN'
  const isArbitro = userRole === 'ARBITRO'
  const isDt = userRole === 'DT'
  const [lineupPickerMatch, setLineupPickerMatch] = useState<Match | null>(null)

  // Quién puede cargar el resultado de UN partido específico:
  //  - admin: cualquier partido del tenant
  //  - árbitro: SÓLO los partidos en los que está asignado (refereeUserIds)
  const canScoreThisMatch = (m: Match): boolean => {
    if (isAdmin) return true
    if (isArbitro) return m.refereeUserIds.includes(currentUserId)
    return false
  }

  // Devuelve los teamIds (home/away) sobre los que el current user puede editar lineup.
  // Vacío = no muestra botón.
  const lineupTeamsForMatch = (m: Match): string[] => {
    if (isAdmin) return [m.homeTeamId, m.awayTeamId]
    if (isArbitro && m.refereeUserIds.includes(currentUserId)) return [m.homeTeamId, m.awayTeamId]
    if (isDt) {
      // DT: sólo los teams del match donde dtUserId === currentUserId
      const teamsLocal: Team[] = teamsData?.data?.data ?? []
      const result: string[] = []
      for (const tid of [m.homeTeamId, m.awayTeamId]) {
        const team = teamsLocal.find(t => t.id === tid)
        if (team && team.dtUserId === currentUserId) result.push(tid)
      }
      return result
    }
    return []
  }

  const [showModal, setShowModal] = useState(false)
  const [editMatch, setEditMatch] = useState<Match | null>(null)
  const [scoreMatch, setScoreMatch] = useState<Match | null>(null)
  const [refereesMatch, setRefereesMatch] = useState<Match | null>(null)  // modal asignación
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)

  // Filtros — '' = todos. Cambiar torneo limpia la jornada si ya no aplica.
  const [filterTournament, setFilterTournament] = useState<string>('')
  const [filterMatchday, setFilterMatchday] = useState<string>('')   // string para el <select>; '' = todas
  const [filterStatus, setFilterStatus] = useState<string>('')

  const { data, isLoading } = useQuery({
    queryKey: ['matches'],
    queryFn: () => matchesApi.getAll(),
  })

  // Cargo torneos y equipos siempre (no sólo cuando abre el modal) — se usan
  // también para el filtro y el modal de quick-result.
  const { data: tournamentsData } = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => tournamentsApi.getAll(),
  })

  const { data: teamsData } = useQuery({
    queryKey: ['teams'],
    queryFn: () => teamsApi.getAll(),
  })

  // Helper: cuando un partido cambia (crear / editar / score / eliminar) hay
  // que invalidar también el cache de standings, sino la tabla de posiciones
  // se queda vieja hasta el próximo F5.
  const invalidateMatchAndStandings = () => {
    queryClient.invalidateQueries({ queryKey: ['matches'] })
    queryClient.invalidateQueries({ queryKey: ['standings'] })
  }

  const createMutation = useMutation({
    mutationFn: matchesApi.create,
    onSuccess: () => {
      invalidateMatchAndStandings()
      setShowModal(false)
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, d }: { id: string; d: { matchDate?: string; matchday?: number; status?: string; homeScore?: number; awayScore?: number; startersPerTeam?: number | null; substitutions?: string; periodMinutes?: number; substitutesCount?: number | null; requiresBackupGoalkeeper?: boolean; minStaffCount?: number } }) =>
      matchesApi.update(id, d),
    onSuccess: () => {
      invalidateMatchAndStandings()
      setEditMatch(null)
      setScoreMatch(null)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => matchesApi.delete(id),
    onSuccess: () => {
      invalidateMatchAndStandings()
      setDeleteConfirmId(null)
    },
  })

  const allMatches: Match[] = data?.data?.data ?? []
  const tournaments: Tournament[] = tournamentsData?.data?.data ?? []
  const teams: Team[] = teamsData?.data?.data ?? []
  const tournamentNameById = Object.fromEntries(tournaments.map(t => [t.id, t.name]))

  // Aplicar filtros (cliente)
  const matches = useMemo(() => {
    const md = filterMatchday ? parseInt(filterMatchday) : null
    return allMatches.filter(m => {
      if (filterTournament && m.tournamentId !== filterTournament) return false
      if (md !== null && m.matchday !== md) return false
      if (filterStatus && m.status !== filterStatus) return false
      return true
    })
  }, [allMatches, filterTournament, filterMatchday, filterStatus])

  // Jornadas disponibles para el dropdown (sólo del torneo seleccionado, si hay).
  const availableMatchdays = useMemo(() => {
    const source = filterTournament
      ? allMatches.filter(m => m.tournamentId === filterTournament)
      : allMatches
    return Array.from(new Set(source.map(m => m.matchday).filter((md): md is number => md != null))).sort((a, b) => a - b)
  }, [allMatches, filterTournament])

  // Agrupar por (torneo, jornada) para mostrar headers visuales.
  // Si no hay matchday, va al final como "Sin jornada".
  const grouped = useMemo(() => {
    const map = new Map<string, { tournamentId: string; matchday: number | null; matches: Match[] }>()
    for (const m of matches) {
      const key = `${m.tournamentId}__${m.matchday ?? 'none'}`
      if (!map.has(key)) map.set(key, { tournamentId: m.tournamentId, matchday: m.matchday, matches: [] })
      map.get(key)!.matches.push(m)
    }
    // Ordenar: por torneo, después por jornada (null al final), después por fecha
    return Array.from(map.values()).sort((a, b) => {
      if (a.tournamentId !== b.tournamentId) return a.tournamentId.localeCompare(b.tournamentId)
      if (a.matchday === null) return 1
      if (b.matchday === null) return -1
      return a.matchday - b.matchday
    }).map(g => ({
      ...g,
      matches: [...g.matches].sort((x, y) => x.matchDate.localeCompare(y.matchDate)),
    }))
  }, [matches])

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-gray-900">{userRole === 'DT' ? 'Mis Partidos' : 'Partidos'}</h1>
        {isAdmin && (
          <button
            onClick={() => setShowModal(true)}
            className="flex items-center gap-2 bg-green-600 text-white px-4 py-2 rounded-lg hover:bg-green-700 transition-colors"
          >
            <Plus size={18} />
            Nuevo partido
          </button>
        )}
      </div>

      {/* Filtros */}
      {allMatches.length > 0 && (
        <div className="bg-white rounded-xl shadow-sm p-4 mb-4 flex flex-wrap items-center gap-3">
          <span className="text-sm font-medium text-gray-600">Filtros:</span>
          <select
            value={filterTournament}
            onChange={e => {
              setFilterTournament(e.target.value)
              // Si la jornada actual ya no existe en el nuevo torneo, limpiarla.
              setFilterMatchday(prev => {
                if (!prev) return prev
                const md = parseInt(prev)
                const stillValid = allMatches.some(m =>
                  (!e.target.value || m.tournamentId === e.target.value) && m.matchday === md
                )
                return stillValid ? prev : ''
              })
            }}
            className="border border-gray-300 rounded-lg px-3 py-1.5 text-sm focus:outline-none focus:ring-2 focus:ring-green-500 bg-white"
          >
            <option value="">Todos los torneos</option>
            {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
          </select>
          {availableMatchdays.length > 0 && (
            <select
              value={filterMatchday}
              onChange={e => setFilterMatchday(e.target.value)}
              className="border border-gray-300 rounded-lg px-3 py-1.5 text-sm focus:outline-none focus:ring-2 focus:ring-green-500 bg-white"
            >
              <option value="">Todas las jornadas</option>
              {availableMatchdays.map(md => <option key={md} value={md}>Jornada {md}</option>)}
            </select>
          )}
          <select
            value={filterStatus}
            onChange={e => setFilterStatus(e.target.value)}
            className="border border-gray-300 rounded-lg px-3 py-1.5 text-sm focus:outline-none focus:ring-2 focus:ring-green-500 bg-white"
          >
            <option value="">Todos los estados</option>
            {allStatuses.map(s => <option key={s} value={s}>{statusLabels[s]}</option>)}
          </select>
          <span className="text-xs text-gray-400 ml-auto">
            {matches.length} de {allMatches.length} partidos
          </span>
        </div>
      )}

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando partidos...</div>
      ) : allMatches.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Swords size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay partidos registrados</p>
          <p className="text-sm text-gray-400 mt-1">Hacé clic en "Nuevo partido" para agregar uno</p>
        </div>
      ) : matches.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <p className="text-gray-500">Ningún partido coincide con los filtros</p>
        </div>
      ) : (
        <div className="space-y-6">
          {grouped.map((group) => (
            <div key={`${group.tournamentId}__${group.matchday}`}>
              {/* Header de grupo: Torneo + Jornada */}
              <div className="flex items-center gap-2 mb-2 px-1">
                <Trophy size={14} className="text-primary-500" />
                <h2 className="text-sm font-semibold text-gray-700">
                  {tournamentNameById[group.tournamentId] ?? 'Torneo'}
                </h2>
                <span className="text-gray-300">•</span>
                <span className="text-sm text-gray-500">
                  {group.matchday !== null ? `Jornada ${group.matchday}` : 'Sin jornada'}
                </span>
                <span className="text-xs text-gray-400 ml-2">({group.matches.length})</span>
              </div>

              <div className="space-y-2">
                {group.matches.map((match) => {
                  const isFinished = match.status === 'FINISHED'
                  const isInScoreableState = match.status === 'SCHEDULED' || match.status === 'LIVE' || isFinished
                  const showQuickScore = isInScoreableState && canScoreThisMatch(match)
                  const lineupTeams = lineupTeamsForMatch(match)
                  return (
                    <div key={match.id} className="bg-white rounded-xl shadow-sm p-4">
                      <div className="flex items-center justify-between gap-3">
                        <div className="flex items-center gap-3 flex-1 justify-center">
                          <span className="font-medium text-gray-900 text-right flex-1">
                            {match.homeTeamName ?? match.homeTeamId.substring(0, 8)}
                          </span>
                          <div className={`flex items-center gap-2 px-4 py-2 rounded-lg min-w-[80px] justify-center ${
                            isFinished ? 'bg-green-50' : 'bg-gray-100'
                          }`}>
                            <span className="font-bold text-lg">{match.homeScore}</span>
                            <span className="text-gray-400">-</span>
                            <span className="font-bold text-lg">{match.awayScore}</span>
                          </div>
                          <span className="font-medium text-gray-900 flex-1">
                            {match.awayTeamName ?? match.awayTeamId.substring(0, 8)}
                          </span>
                        </div>
                        <div className="flex items-center gap-2 flex-shrink-0">
                          <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${statusColors[match.status] ?? 'bg-gray-100'}`}>
                            {statusLabels[match.status] ?? match.status}
                          </span>
                          {showQuickScore && (
                            <button
                              onClick={() => setScoreMatch(match)}
                              title={isFinished ? 'Editar resultado' : 'Cargar resultado'}
                              className="p-1.5 text-green-600 hover:text-green-700 hover:bg-green-50 rounded-lg transition-colors"
                            >
                              <ClipboardCheck size={16} />
                            </button>
                          )}
                          {(isAdmin || (isArbitro && match.refereeUserIds.includes(currentUserId))) && (
                            <Link
                              to={`/matches/${match.id}/cedula`}
                              title="Cédula arbitral"
                              className="p-1.5 text-purple-600 hover:text-purple-700 hover:bg-purple-50 rounded-lg transition-colors"
                            >
                              <FileText size={16} />
                            </Link>
                          )}
                          {lineupTeams.length > 0 && (
                            lineupTeams.length === 1 ? (
                              <Link
                                to={`/matches/${match.id}/lineup/${lineupTeams[0]}`}
                                title="Cargar alineación"
                                className={`p-1.5 rounded-lg transition-colors flex items-center gap-1 ${
                                  isDt
                                    ? 'text-white bg-blue-600 hover:bg-blue-700 px-2.5 text-xs font-medium'
                                    : 'text-blue-600 hover:text-blue-700 hover:bg-blue-50'
                                }`}
                              >
                                <ClipboardList size={16} />
                                {isDt && <span>Alineación</span>}
                              </Link>
                            ) : (
                              <button
                                onClick={() => setLineupPickerMatch(match)}
                                title="Cargar alineación"
                                className="p-1.5 text-blue-600 hover:text-blue-700 hover:bg-blue-50 rounded-lg transition-colors"
                              >
                                <ClipboardList size={16} />
                              </button>
                            )
                          )}
                          {isAdmin && (
                            <button onClick={() => setRefereesMatch(match)}
                              title="Asignar árbitros"
                              className="p-1.5 text-amber-600 hover:text-amber-700 hover:bg-amber-50 rounded-lg transition-colors">
                              <UserCog size={16} />
                            </button>
                          )}
                          {isAdmin && (
                            <>
                              <button onClick={() => setEditMatch(match)}
                                title="Editar todo"
                                className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg transition-colors">
                                <Pencil size={15} />
                              </button>
                              <button onClick={() => setDeleteConfirmId(match.id)}
                                title="Eliminar"
                                className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors">
                                <Trash2 size={15} />
                              </button>
                            </>
                          )}
                        </div>
                      </div>
                      <p className="text-xs text-gray-400 text-center mt-2">
                        {new Date(match.matchDate).toLocaleDateString('es-MX', {
                          weekday: 'short', day: 'numeric', month: 'short',
                          hour: '2-digit', minute: '2-digit'
                        })}
                      </p>
                    </div>
                  )
                })}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Quick result modal */}
      {scoreMatch && (
        <QuickResultModal
          match={scoreMatch}
          onClose={() => setScoreMatch(null)}
          onSubmit={(d) => updateMutation.mutate({ id: scoreMatch.id, d })}
          isLoading={updateMutation.isPending}
        />
      )}

      {/* Referees assignment modal — sólo admin */}
      {refereesMatch && (
        <RefereesModal
          match={refereesMatch}
          onClose={() => setRefereesMatch(null)}
          onSaved={() => {
            // Las asignaciones cambiaron → refrescar los matches para actualizar
            // refereeUserIds (afecta a quién se le muestra el botón quick-result).
            queryClient.invalidateQueries({ queryKey: ['matches'] })
            setRefereesMatch(null)
          }}
        />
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

      {lineupPickerMatch && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <h2 className="text-lg font-semibold mb-1">¿Qué equipo?</h2>
            <p className="text-sm text-gray-500 mb-4">Cargá la alineación para uno de los equipos del partido.</p>
            <div className="space-y-2">
              <button
                onClick={() => {
                  navigate(`/matches/${lineupPickerMatch.id}/lineup/${lineupPickerMatch.homeTeamId}`)
                  setLineupPickerMatch(null)
                }}
                className="w-full px-4 py-3 border border-gray-300 rounded-lg hover:bg-blue-50 hover:border-blue-300 text-left text-sm font-medium"
              >
                <span className="text-xs text-gray-500 block">Local</span>
                {lineupPickerMatch.homeTeamName ?? lineupPickerMatch.homeTeamId.substring(0, 8)}
              </button>
              <button
                onClick={() => {
                  navigate(`/matches/${lineupPickerMatch.id}/lineup/${lineupPickerMatch.awayTeamId}`)
                  setLineupPickerMatch(null)
                }}
                className="w-full px-4 py-3 border border-gray-300 rounded-lg hover:bg-blue-50 hover:border-blue-300 text-left text-sm font-medium"
              >
                <span className="text-xs text-gray-500 block">Visitante</span>
                {lineupPickerMatch.awayTeamName ?? lineupPickerMatch.awayTeamId.substring(0, 8)}
              </button>
            </div>
            <button
              onClick={() => setLineupPickerMatch(null)}
              className="w-full mt-4 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium"
            >
              Cancelar
            </button>
          </div>
        </div>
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
  onSubmit: (d: { matchDate?: string; matchday?: number; status?: string; homeScore?: number; awayScore?: number; startersPerTeam?: number | null; substitutions?: string; periodMinutes?: number; substitutesCount?: number | null; requiresBackupGoalkeeper?: boolean; minStaffCount?: number }) => void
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
  // V3: prefilled con valores actuales del partido
  const [starters, setStarters] = useState<number | null>(match.startersPerTeam)
  const [subs, setSubs] = useState<string>(match.substitutions)
  const [period, setPeriod] = useState<number>(match.periodMinutes)
  // Phase B
  const [subsCount, setSubsCount] = useState<number | null>(match.substitutesCount)
  const [requiresBackupGK, setRequiresBackupGK] = useState<boolean>(match.requiresBackupGoalkeeper)
  const [minStaff, setMinStaff] = useState<number>(match.minStaffCount)

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    onSubmit({
      matchDate: `${date}T${time}:00Z`,
      matchday: matchday ? parseInt(matchday) : undefined,
      status,
      homeScore: parseInt(homeScore) || 0,
      awayScore: parseInt(awayScore) || 0,
      startersPerTeam: starters,
      substitutions: subs,
      periodMinutes: period,
      substitutesCount: subsCount,
      requiresBackupGoalkeeper: requiresBackupGK,
      minStaffCount: minStaff,
    })
  }

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-md max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between p-6 border-b sticky top-0 bg-white z-10">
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

          {/* V3: 3 selectores de formato (prefilled con los valores del partido) */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Titulares por equipo</label>
            <select value={starters === null ? 'NULL' : String(starters)}
              onChange={e => setStarters(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {STARTERS_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Sustituciones</label>
            <select value={subs} onChange={e => setSubs(e.target.value)}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {SUBS_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Duración por tiempo</label>
            <select value={period} onChange={e => setPeriod(parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {PERIOD_OPTIONS.map(p => <option key={p} value={p}>{p} min</option>)}
            </select>
          </div>
          {/* Phase B */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Suplentes en alineación</label>
            <select value={subsCount === null ? 'NULL' : String(subsCount)}
              onChange={e => setSubsCount(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {SUBSTITUTES_COUNT_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Mínimo cuerpo técnico</label>
            <select value={minStaff} onChange={e => setMinStaff(parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {MIN_STAFF_OPTIONS.map(n => <option key={n} value={n}>{n}</option>)}
            </select>
          </div>
          <div>
            <label className="inline-flex items-center gap-2 cursor-pointer">
              <input type="checkbox" checked={requiresBackupGK}
                onChange={e => setRequiresBackupGK(e.target.checked)}
                className="w-4 h-4 text-green-600 rounded focus:ring-green-500" />
              <span className="text-sm text-gray-700">Portero suplente obligatorio</span>
            </label>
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
  onSubmit: (data: { tournamentId: string; homeTeamId: string; awayTeamId: string; matchDate: string; matchday: number; startersPerTeam: number | null; substitutions: string; periodMinutes: number; substitutesCount: number | null; requiresBackupGoalkeeper: boolean; minStaffCount: number }) => void
  isLoading: boolean
  error: string | null
}) {
  const initialTournament = tournaments[0]
  const [tournamentId, setTournamentId] = useState(initialTournament?.id ?? '')
  const [homeTeamId, setHomeTeamId] = useState('')
  const [awayTeamId, setAwayTeamId] = useState('')
  const [date, setDate] = useState('')
  const [time, setTime] = useState('15:00')
  const [matchday, setMatchday] = useState('')
  // V3: prefill desde el torneo elegido. Cuando cambia el torneo, repobla.
  const [starters, setStarters] = useState<number | null>(initialTournament?.startersPerTeam ?? 11)
  const [subs, setSubs] = useState<string>(initialTournament?.substitutions ?? '3')
  const [period, setPeriod] = useState<number>(initialTournament?.periodMinutes ?? 45)
  const [subsCount, setSubsCount] = useState<number | null>(initialTournament?.substitutesCount ?? 7)
  const [requiresBackupGK, setRequiresBackupGK] = useState<boolean>(initialTournament?.requiresBackupGoalkeeper ?? false)
  const [minStaff, setMinStaff] = useState<number>(initialTournament?.minStaffCount ?? 1)

  // Sólo equipos del torneo elegido. Un equipo pertenece a UN torneo, así que
  // mostrar todos no tiene sentido y permitiría crear partidos cross-tournament.
  const teamsInTournament = teams.filter(t => t.tournamentId === tournamentId)

  // Si el usuario cambia de torneo, resetear los equipos elegidos y repoblar
  // los selectores de formato con los defaults del nuevo torneo.
  const onTournamentChange = (newId: string) => {
    setTournamentId(newId)
    setHomeTeamId('')
    setAwayTeamId('')
    const t = tournaments.find(x => x.id === newId)
    if (t) {
      setStarters(t.startersPerTeam)
      setSubs(t.substitutions)
      setPeriod(t.periodMinutes)
      setSubsCount(t.substitutesCount)
      setRequiresBackupGK(t.requiresBackupGoalkeeper)
      setMinStaff(t.minStaffCount)
    }
  }

  const matchdayNum = parseInt(matchday)
  const isValid = !!(tournamentId && homeTeamId && awayTeamId && homeTeamId !== awayTeamId && date && !isNaN(matchdayNum) && matchdayNum >= 1)

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!isValid) return
    onSubmit({ tournamentId, homeTeamId, awayTeamId, matchDate: `${date}T${time}:00Z`, matchday: matchdayNum, startersPerTeam: starters, substitutions: subs, periodMinutes: period, substitutesCount: subsCount, requiresBackupGoalkeeper: requiresBackupGK, minStaffCount: minStaff })
  }

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-md max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between p-6 border-b sticky top-0 bg-white z-10">
          <h2 className="text-lg font-semibold text-gray-900">Nuevo Partido</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600 text-2xl leading-none">&times;</button>
        </div>
        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          {error && <div className="bg-red-50 text-red-700 text-sm p-3 rounded-lg">{error}</div>}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Torneo</label>
            <select value={tournamentId} onChange={e => onTournamentChange(e.target.value)} required
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              <option value="">Seleccioná un torneo</option>
              {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
            </select>
          </div>
          {tournamentId && teamsInTournament.length < 2 && (
            <div className="bg-amber-50 border border-amber-200 rounded-lg p-2 text-xs text-amber-800">
              Este torneo tiene menos de 2 equipos. Agregá equipos al torneo antes de crear partidos.
            </div>
          )}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Equipo local</label>
            <select value={homeTeamId} onChange={e => setHomeTeamId(e.target.value)} required disabled={!tournamentId}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500 disabled:bg-gray-100">
              <option value="">Seleccioná equipo local</option>
              {teamsInTournament.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Equipo visitante</label>
            <select value={awayTeamId} onChange={e => setAwayTeamId(e.target.value)} required disabled={!tournamentId}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500 disabled:bg-gray-100">
              <option value="">Seleccioná equipo visitante</option>
              {teamsInTournament.filter(t => t.id !== homeTeamId).map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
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
            <label className="block text-sm font-medium text-gray-700 mb-1">Jornada *</label>
            <input type="number" value={matchday} onChange={e => setMatchday(e.target.value)} min="1" required placeholder="ej: 1"
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500" />
          </div>
          {/* V3: 3 selectores de formato (heredan del torneo, editables por partido) */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Titulares por equipo</label>
            <select value={starters === null ? 'NULL' : String(starters)}
              onChange={e => setStarters(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {STARTERS_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Sustituciones</label>
            <select value={subs} onChange={e => setSubs(e.target.value)}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {SUBS_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Duración por tiempo</label>
            <select value={period} onChange={e => setPeriod(parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {PERIOD_OPTIONS.map(p => <option key={p} value={p}>{p} min</option>)}
            </select>
          </div>
          {/* Phase B */}
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Suplentes en alineación</label>
            <select value={subsCount === null ? 'NULL' : String(subsCount)}
              onChange={e => setSubsCount(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {SUBSTITUTES_COUNT_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Mínimo cuerpo técnico</label>
            <select value={minStaff} onChange={e => setMinStaff(parseInt(e.target.value))}
              className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-green-500">
              {MIN_STAFF_OPTIONS.map(n => <option key={n} value={n}>{n}</option>)}
            </select>
          </div>
          <div>
            <label className="inline-flex items-center gap-2 cursor-pointer">
              <input type="checkbox" checked={requiresBackupGK}
                onChange={e => setRequiresBackupGK(e.target.checked)}
                className="w-4 h-4 text-green-600 rounded focus:ring-green-500" />
              <span className="text-sm text-gray-700">Portero suplente obligatorio</span>
            </label>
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

/**
 * Modal minimalista para cargar/editar el resultado de un partido.
 * Sólo pide los goles y al guardar marca el partido como FINISHED.
 * Pensado para entrar muchos resultados rápido sin tocar fecha/jornada/etc.
 */
function QuickResultModal({ match, onClose, onSubmit, isLoading }: {
  match: Match
  onClose: () => void
  onSubmit: (d: { status: string; homeScore: number; awayScore: number }) => void
  isLoading: boolean
}) {
  const [home, setHome] = useState(match.homeScore.toString())
  const [away, setAway] = useState(match.awayScore.toString())

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    onSubmit({
      status: 'FINISHED',
      homeScore: parseInt(home) || 0,
      awayScore: parseInt(away) || 0,
    })
  }

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-md">
        <div className="flex items-center justify-between p-6 border-b">
          <div className="flex items-center gap-2">
            <ClipboardCheck size={20} className="text-green-600" />
            <h2 className="text-lg font-semibold text-gray-900">Cargar resultado</h2>
          </div>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600 text-2xl leading-none">&times;</button>
        </div>
        <form onSubmit={handleSubmit} className="p-6 space-y-5">
          <p className="text-xs text-gray-500 text-center">
            Al guardar, el partido se marca como <strong>Finalizado</strong> y la tabla de posiciones se actualiza.
          </p>

          <div className="flex items-center gap-3">
            <div className="flex-1 text-right">
              <p className="text-sm font-medium text-gray-900 truncate">
                {match.homeTeamName ?? match.homeTeamId.substring(0, 8)}
              </p>
              <p className="text-xs text-gray-400">Local</p>
            </div>
            <input
              type="number" min="0" inputMode="numeric"
              value={home} onChange={e => setHome(e.target.value)}
              className="w-16 text-center text-2xl font-bold border-2 border-gray-300 rounded-lg px-2 py-3 focus:outline-none focus:border-green-500"
              autoFocus
            />
            <span className="text-2xl text-gray-300 font-bold">-</span>
            <input
              type="number" min="0" inputMode="numeric"
              value={away} onChange={e => setAway(e.target.value)}
              className="w-16 text-center text-2xl font-bold border-2 border-gray-300 rounded-lg px-2 py-3 focus:outline-none focus:border-green-500"
            />
            <div className="flex-1">
              <p className="text-sm font-medium text-gray-900 truncate">
                {match.awayTeamName ?? match.awayTeamId.substring(0, 8)}
              </p>
              <p className="text-xs text-gray-400">Visitante</p>
            </div>
          </div>

          <div className="flex gap-3 pt-2">
            <button type="button" onClick={onClose}
              className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
              Cancelar
            </button>
            <button type="submit" disabled={isLoading}
              className="flex-1 bg-green-600 text-white py-2 rounded-lg hover:bg-green-700 disabled:opacity-50 text-sm font-medium">
              {isLoading ? 'Guardando...' : 'Marcar finalizado'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}

// ───────────────────────────────────────────────────────────
// Modal de asignación de árbitros (sólo admin)
// ───────────────────────────────────────────────────────────

interface ManagedUserLite {
  id: string
  name: string
  email: string
  role: string
  isActive: boolean
  licenseNumber: string | null
}

interface RefereeAssignment {
  role: RefereeRole
  userId: string | null
  name: string
  licenseNumber: string
  noLogin: boolean
}

const REFEREE_ROLES: RefereeRole[] = ['CENTRAL', 'ASSISTANT_1', 'ASSISTANT_2']
const ROLE_LABELS: Record<RefereeRole, string> = {
  CENTRAL: 'Árbitro Central',
  ASSISTANT_1: 'Asistente 1',
  ASSISTANT_2: 'Asistente 2',
}

function RefereesModal({ match, onClose, onSaved }: {
  match: Match
  onClose: () => void
  onSaved: () => void
}) {
  const queryClient = useQueryClient()

  const { data: refsData, isLoading: loadingRefs } = useQuery({
    queryKey: ['match-referees', match.id],
    queryFn: () => matchRefereesApi.list(match.id),
  })

  const { data: usersData } = useQuery({
    queryKey: ['admin-users'],
    queryFn: () => usersApi.getAll(),
  })

  const arbitros: ManagedUserLite[] = (usersData?.data?.data ?? [])
    .filter((u: ManagedUserLite) => u.role === 'ARBITRO' && u.isActive)

  const [slots, setSlots] = useState<Record<RefereeRole, RefereeAssignment | null>>({
    CENTRAL: null, ASSISTANT_1: null, ASSISTANT_2: null,
  })
  const [hydrated, setHydrated] = useState(false)

  // Cargar las asignaciones existentes en el form local cuando llegan
  if (refsData && !hydrated) {
    const refs = refsData.data?.data as Array<{
      role: RefereeRole
      userId: string | null
      name: string
      licenseNumber: string | null
    }> | undefined
    if (refs) {
      const next: Record<RefereeRole, RefereeAssignment | null> = {
        CENTRAL: null, ASSISTANT_1: null, ASSISTANT_2: null,
      }
      for (const r of refs) {
        next[r.role] = {
          role: r.role,
          userId: r.userId,
          name: r.name,
          licenseNumber: r.licenseNumber ?? '',
          noLogin: r.userId === null,
        }
      }
      setSlots(next)
      setHydrated(true)
    }
  }

  const setSlot = (role: RefereeRole, value: RefereeAssignment | null) => {
    setSlots((prev) => ({ ...prev, [role]: value }))
  }

  const enableSlot = (role: RefereeRole, mode: 'user' | 'free') => {
    setSlot(role, {
      role, userId: null, name: '', licenseNumber: '',
      noLogin: mode === 'free',
    })
  }

  const saveMutation = useMutation({
    mutationFn: () => {
      const referees: MatchRefereePayload[] = []
      for (const role of REFEREE_ROLES) {
        const slot = slots[role]
        if (!slot) continue
        if (slot.noLogin) {
          if (!slot.name.trim()) continue
          referees.push({
            role, userId: null,
            name: slot.name.trim(),
            licenseNumber: slot.licenseNumber.trim() || null,
          })
        } else {
          if (!slot.userId) continue
          referees.push({ role, userId: slot.userId, name: null, licenseNumber: null })
        }
      }
      return matchRefereesApi.setAll(match.id, referees)
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['match-referees', match.id] })
      onSaved()
    },
  })

  const homeName = match.homeTeamName ?? match.homeTeamId.substring(0, 8)
  const awayName = match.awayTeamName ?? match.awayTeamId.substring(0, 8)
  const errorMsg = (saveMutation.error as { response?: { data?: { error?: string } } } | null)?.response?.data?.error

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-xl max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between p-5 border-b">
          <div className="flex items-center gap-2">
            <UserCog size={20} className="text-amber-600" />
            <div>
              <h2 className="text-lg font-semibold text-gray-900">Árbitros del partido</h2>
              <p className="text-xs text-gray-500">{homeName} vs {awayName}</p>
            </div>
          </div>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600 text-2xl leading-none">&times;</button>
        </div>

        <div className="p-5 space-y-3">
          {loadingRefs ? (
            <div className="text-center py-8 text-gray-500 text-sm">Cargando...</div>
          ) : (
            REFEREE_ROLES.map((role) => {
              const slot = slots[role]
              return (
                <div key={role} className="border border-gray-200 rounded-xl p-3">
                  <div className="flex items-center justify-between mb-2">
                    <p className="text-sm font-semibold text-gray-700">{ROLE_LABELS[role]}</p>
                    {slot && (
                      <button onClick={() => setSlot(role, null)}
                        className="text-xs text-red-600 hover:text-red-700 flex items-center gap-1">
                        <XIcon size={12} /> Quitar
                      </button>
                    )}
                  </div>

                  {!slot ? (
                    <div className="flex gap-2">
                      <button
                        onClick={() => enableSlot(role, 'user')}
                        disabled={arbitros.length === 0}
                        title={arbitros.length === 0 ? 'No hay árbitros registrados' : ''}
                        className="text-xs px-3 py-1.5 border border-gray-300 rounded-lg hover:bg-gray-50 disabled:opacity-50 disabled:cursor-not-allowed"
                      >
                        + Árbitro registrado
                      </button>
                      <button
                        onClick={() => enableSlot(role, 'free')}
                        className="text-xs px-3 py-1.5 border border-gray-300 rounded-lg hover:bg-gray-50"
                      >
                        + Sin login (nombre libre)
                      </button>
                    </div>
                  ) : slot.noLogin ? (
                    <div className="grid grid-cols-2 gap-2">
                      <input type="text" placeholder="Nombre" value={slot.name}
                        onChange={(e) => setSlot(role, { ...slot, name: e.target.value })}
                        className="px-3 py-2 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-amber-500" />
                      <input type="text" placeholder="Licencia (opcional)" value={slot.licenseNumber}
                        onChange={(e) => setSlot(role, { ...slot, licenseNumber: e.target.value })}
                        className="px-3 py-2 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-amber-500" />
                    </div>
                  ) : (
                    <select value={slot.userId ?? ''}
                      onChange={(e) => {
                        const u = arbitros.find(a => a.id === e.target.value)
                        setSlot(role, {
                          ...slot,
                          userId: e.target.value || null,
                          name: u?.name ?? '',
                          licenseNumber: u?.licenseNumber ?? '',
                        })
                      }}
                      className="w-full px-3 py-2 border border-gray-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-amber-500 bg-white">
                      <option value="">Seleccioná un árbitro</option>
                      {arbitros.map(a => (
                        <option key={a.id} value={a.id}>
                          {a.name}{a.licenseNumber ? ` — ${a.licenseNumber}` : ''}
                        </option>
                      ))}
                    </select>
                  )}
                </div>
              )
            })
          )}

          {errorMsg && (
            <div className="bg-red-50 text-red-700 text-sm p-3 rounded-lg">{errorMsg}</div>
          )}
        </div>

        <div className="flex gap-3 p-5 border-t">
          <button onClick={onClose}
            className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
            Cancelar
          </button>
          <button onClick={() => saveMutation.mutate()} disabled={saveMutation.isPending}
            className="flex-1 bg-amber-600 text-white py-2 rounded-lg hover:bg-amber-700 disabled:opacity-50 text-sm font-medium">
            {saveMutation.isPending ? 'Guardando...' : 'Guardar asignación'}
          </button>
        </div>
      </div>
    </div>
  )
}
