import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { tournamentsApi } from '../services/api'
import { Trophy, Calendar, BarChart3, Plus, Pencil, Trash2 } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuthStore } from '../store/authStore'

interface Tournament {
  id: string
  name: string
  format: string
  status: string
  startDate: string | null
  endDate: string | null
  matchCount?: number
  startersPerTeam: number | null
  substitutions: string
  periodMinutes: number
  substitutesCount: number | null
  requiresBackupGoalkeeper: boolean
  minStaffCount: number
}

// V3: opciones compartidas con MatchesPage.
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
const PERIOD_OPTIONS: number[] = Array.from({ length: 31 }, (_, i) => 15 + i) // 15..45
const SUBSTITUTES_COUNT_OPTIONS: Array<{ value: number | null; label: string }> = [
  { value: 0, label: '0' },
  ...Array.from({ length: 15 }, (_, i) => ({ value: i + 1, label: String(i + 1) })),
  { value: null, label: 'Libre' },
]
const MIN_STAFF_OPTIONS: number[] = Array.from({ length: 11 }, (_, i) => i) // 0..10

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

const formats = ['LEAGUE', 'KNOCKOUT', 'GROUP_STAGE']

export default function TournamentsPage() {
  const queryClient = useQueryClient()
  const userRole = useAuthStore((s) => s.user?.role)
  const isAdmin = userRole === 'ADMIN_L1' || userRole === 'ADMIN_L2' || userRole === 'SUPER_ADMIN'
  const [generatingId, setGeneratingId] = useState<string | null>(null)
  const [showForm, setShowForm] = useState(false)
  const [newName, setNewName] = useState('')
  const [newFormat, setNewFormat] = useState('LEAGUE')
  // V3: defaults de formato del torneo nuevo
  const [newStarters, setNewStarters] = useState<number | null>(11)
  const [newSubs, setNewSubs] = useState<string>('3')
  const [newPeriod, setNewPeriod] = useState<number>(45)
  // Phase B: 3 nuevos defaults
  const [newSubsCount, setNewSubsCount] = useState<number | null>(7)
  const [newRequiresBackupGK, setNewRequiresBackupGK] = useState<boolean>(false)
  const [newMinStaff, setNewMinStaff] = useState<number>(1)
  const [editTournament, setEditTournament] = useState<Tournament | null>(null)
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)
  // V3: modal "Generar Jornadas" — pide los 3 valores explícitos al user
  // antes de generar. Se inicializan con defaults sensatos (11/3/45) y
  // se pueden override.
  const [generateForTournament, setGenerateForTournament] = useState<Tournament | null>(null)
  const [genStarters, setGenStarters] = useState<number | null>(11)
  const [genSubs, setGenSubs] = useState<string>('3')
  const [genPeriod, setGenPeriod] = useState<number>(45)
  const [genSubsCount, setGenSubsCount] = useState<number | null>(7)
  const [genRequiresBackupGK, setGenRequiresBackupGK] = useState<boolean>(false)
  const [genMinStaff, setGenMinStaff] = useState<number>(1)

  const { data, isLoading } = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => tournamentsApi.getAll(),
    // Mantener el último valor conocido aunque el refetch on mount falle.
    placeholderData: (prev) => prev,
    staleTime: 30_000,
    retry: 1,
  })

  const createMutation = useMutation({
    mutationFn: (d: { name: string; format: string; startersPerTeam: number | null; substitutions: string; periodMinutes: number; substitutesCount: number | null; requiresBackupGoalkeeper: boolean; minStaffCount: number }) => tournamentsApi.create(d),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['tournaments'] })
      setShowForm(false)
      setNewName('')
      setNewFormat('LEAGUE')
      setNewStarters(11)
      setNewSubs('3')
      setNewPeriod(45)
      setNewSubsCount(7)
      setNewRequiresBackupGK(false)
      setNewMinStaff(1)
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, d }: { id: string; d: { name: string; format: string; startersPerTeam: number | null; substitutions: string; periodMinutes: number; substitutesCount: number | null; requiresBackupGoalkeeper: boolean; minStaffCount: number } }) =>
      tournamentsApi.update(id, d),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['tournaments'] })
      setEditTournament(null)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => tournamentsApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['tournaments'] })
      setDeleteConfirmId(null)
    },
  })

  const generateMutation = useMutation({
    mutationFn: (args: { tournamentId: string; startersPerTeam: number | null; substitutions: string; periodMinutes: number; substitutesCount: number | null; requiresBackupGoalkeeper: boolean; minStaffCount: number }) =>
      tournamentsApi.generateFixtures(args.tournamentId, {
        doubleRound: true,
        startersPerTeam: args.startersPerTeam,
        substitutions: args.substitutions,
        periodMinutes: args.periodMinutes,
        substitutesCount: args.substitutesCount,
        requiresBackupGoalkeeper: args.requiresBackupGoalkeeper,
        minStaffCount: args.minStaffCount,
      }),
    onSuccess: () => {
      // refetch (no solo invalidate) para que matchCount se actualice ya y
      // el botón "Generar Jornadas" desaparezca sin esperar al stale time.
      queryClient.refetchQueries({ queryKey: ['tournaments'] })
      queryClient.invalidateQueries({ queryKey: ['matches'] })
      setGeneratingId(null)
      setGenerateForTournament(null)
    },
    onError: () => setGeneratingId(null),
  })

  const openGenerate = (t: Tournament) => {
    // Pre-llenar los selectores con los defaults que tenga el torneo;
    // si vienen vacíos, usar 11/3/45.
    setGenStarters(t.startersPerTeam ?? 11)
    setGenSubs(t.substitutions || '3')
    setGenPeriod(t.periodMinutes || 45)
    setGenSubsCount(t.substitutesCount ?? 7)
    setGenRequiresBackupGK(t.requiresBackupGoalkeeper ?? false)
    setGenMinStaff(t.minStaffCount ?? 1)
    setGenerateForTournament(t)
  }

  const tournaments: Tournament[] = data?.data?.data ?? []

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-gray-900">Torneos</h1>
        {isAdmin && (
          <button
            onClick={() => setShowForm(!showForm)}
            className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
          >
            <Plus size={20} />
            Nuevo Torneo
          </button>
        )}
      </div>

      {showForm && (
        <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
          <h2 className="text-lg font-semibold mb-4">Crear Torneo</h2>
          <form
            onSubmit={(e) => { e.preventDefault(); createMutation.mutate({ name: newName, format: newFormat, startersPerTeam: newStarters, substitutions: newSubs, periodMinutes: newPeriod, substitutesCount: newSubsCount, requiresBackupGoalkeeper: newRequiresBackupGK, minStaffCount: newMinStaff }) }}
            className="space-y-4"
          >
            <div className="flex gap-4 items-end">
              <div className="flex-1">
                <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
                <input type="text" value={newName} onChange={e => setNewName(e.target.value)} required
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                  placeholder="Liga Apertura 2026" />
              </div>
              <div className="w-48">
                <label className="block text-sm font-medium text-gray-700 mb-1">Formato</label>
                <select value={newFormat} onChange={e => setNewFormat(e.target.value)}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {formats.map(f => <option key={f} value={f}>{formatLabels[f]}</option>)}
                </select>
              </div>
            </div>
            {/* V3: Selectores de formato (defaults heredados por los partidos) */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Titulares por equipo</label>
                <select value={newStarters === null ? 'NULL' : String(newStarters)}
                  onChange={e => setNewStarters(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {STARTERS_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Sustituciones</label>
                <select value={newSubs} onChange={e => setNewSubs(e.target.value)}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {SUBS_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Duración por tiempo</label>
                <select value={newPeriod} onChange={e => setNewPeriod(parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {PERIOD_OPTIONS.map(p => <option key={p} value={p}>{p} min</option>)}
                </select>
              </div>
            </div>
            {/* Phase B: lineup-related defaults */}
            <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Suplentes en alineación</label>
                <select value={newSubsCount === null ? 'NULL' : String(newSubsCount)}
                  onChange={e => setNewSubsCount(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {SUBSTITUTES_COUNT_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Mínimo cuerpo técnico</label>
                <select value={newMinStaff} onChange={e => setNewMinStaff(parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {MIN_STAFF_OPTIONS.map(n => <option key={n} value={n}>{n}</option>)}
                </select>
              </div>
              <div className="flex items-end">
                <label className="inline-flex items-center gap-2 cursor-pointer">
                  <input type="checkbox" checked={newRequiresBackupGK}
                    onChange={e => setNewRequiresBackupGK(e.target.checked)}
                    className="w-4 h-4 text-primary-600 rounded focus:ring-primary-500" />
                  <span className="text-sm text-gray-700">Portero suplente obligatorio</span>
                </label>
              </div>
            </div>
            <div className="flex justify-end">
              <button type="submit" disabled={createMutation.isPending}
                className="bg-primary-600 hover:bg-primary-700 text-white px-6 py-2 rounded-lg transition-colors disabled:opacity-50">
                {createMutation.isPending ? 'Creando...' : 'Crear'}
              </button>
            </div>
          </form>
        </div>
      )}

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
              <div className="flex items-start justify-between mb-3">
                <div className="flex-1 min-w-0">
                  <h3 className="font-semibold text-gray-900 text-lg truncate">{t.name}</h3>
                  <p className="text-sm text-gray-500">Formato: {formatLabels[t.format] ?? t.format}</p>
                </div>
                <div className="flex items-center gap-1 ml-2 flex-shrink-0">
                  <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${statusColors[t.status] ?? 'bg-gray-100'}`}>
                    {statusLabels[t.status] ?? t.status}
                  </span>
                  {isAdmin && (
                    <>
                      <button onClick={() => setEditTournament(t)}
                        className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg transition-colors ml-1">
                        <Pencil size={15} />
                      </button>
                      <button onClick={() => setDeleteConfirmId(t.id)}
                        className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors">
                        <Trash2 size={15} />
                      </button>
                    </>
                  )}
                </div>
              </div>
              {t.startDate && <p className="text-sm text-gray-400 mb-3">Inicio: {t.startDate}</p>}

              <div className="flex gap-2 mt-4 pt-4 border-t border-gray-100">
                {isAdmin && (t.status === 'DRAFT' || (t.status === 'ACTIVE' && (t.matchCount ?? 0) === 0)) && (
                  <button
                    onClick={() => openGenerate(t)}
                    disabled={generatingId === t.id}
                    className="flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-white bg-primary-600 rounded-lg hover:bg-primary-700 disabled:opacity-50 transition-colors"
                  >
                    <Calendar size={14} />
                    {generatingId === t.id ? 'Generando...' : 'Generar Jornadas'}
                  </button>
                )}
                {(t.status === 'ACTIVE' || t.status === 'FINISHED') && (
                  <Link to="/standings"
                    className="flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-primary-700 bg-primary-50 rounded-lg hover:bg-primary-100 transition-colors">
                    <BarChart3 size={14} />
                    Ver Posiciones
                  </Link>
                )}
                <Link to={`/matches?tournamentId=${t.id}`}
                  className="flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-gray-600 bg-gray-100 rounded-lg hover:bg-gray-200 transition-colors">
                  Ver Partidos
                </Link>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Edit Modal */}
      {editTournament && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <h2 className="text-lg font-semibold mb-4">Editar Torneo</h2>
            <form
              onSubmit={(e) => {
                e.preventDefault()
                updateMutation.mutate({
                  id: editTournament.id,
                  d: {
                    name: editTournament.name,
                    format: editTournament.format,
                    startersPerTeam: editTournament.startersPerTeam,
                    substitutions: editTournament.substitutions,
                    periodMinutes: editTournament.periodMinutes,
                    substitutesCount: editTournament.substitutesCount,
                    requiresBackupGoalkeeper: editTournament.requiresBackupGoalkeeper,
                    minStaffCount: editTournament.minStaffCount,
                  },
                })
              }}
              className="space-y-4"
            >
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
                <input type="text" value={editTournament.name}
                  onChange={e => setEditTournament({ ...editTournament, name: e.target.value })} required
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Formato</label>
                <select value={editTournament.format}
                  onChange={e => setEditTournament({ ...editTournament, format: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {formats.map(f => <option key={f} value={f}>{formatLabels[f]}</option>)}
                </select>
              </div>
              {/* V3: Selectores de formato */}
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Titulares por equipo</label>
                <select
                  value={editTournament.startersPerTeam === null ? 'NULL' : String(editTournament.startersPerTeam)}
                  onChange={e => setEditTournament({ ...editTournament, startersPerTeam: e.target.value === 'NULL' ? null : parseInt(e.target.value) })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {STARTERS_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Sustituciones</label>
                <select value={editTournament.substitutions}
                  onChange={e => setEditTournament({ ...editTournament, substitutions: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {SUBS_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Duración por tiempo</label>
                <select value={editTournament.periodMinutes}
                  onChange={e => setEditTournament({ ...editTournament, periodMinutes: parseInt(e.target.value) })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {PERIOD_OPTIONS.map(p => <option key={p} value={p}>{p} min</option>)}
                </select>
              </div>
              {/* Phase B: lineup-related */}
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Suplentes en alineación</label>
                <select value={editTournament.substitutesCount === null ? 'NULL' : String(editTournament.substitutesCount)}
                  onChange={e => setEditTournament({ ...editTournament, substitutesCount: e.target.value === 'NULL' ? null : parseInt(e.target.value) })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {SUBSTITUTES_COUNT_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Mínimo cuerpo técnico</label>
                <select value={editTournament.minStaffCount}
                  onChange={e => setEditTournament({ ...editTournament, minStaffCount: parseInt(e.target.value) })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                  {MIN_STAFF_OPTIONS.map(n => <option key={n} value={n}>{n}</option>)}
                </select>
              </div>
              <div>
                <label className="inline-flex items-center gap-2 cursor-pointer">
                  <input type="checkbox" checked={editTournament.requiresBackupGoalkeeper}
                    onChange={e => setEditTournament({ ...editTournament, requiresBackupGoalkeeper: e.target.checked })}
                    className="w-4 h-4 text-primary-600 rounded focus:ring-primary-500" />
                  <span className="text-sm text-gray-700">Portero suplente obligatorio</span>
                </label>
              </div>
              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => setEditTournament(null)}
                  className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">Cancelar</button>
                <button type="submit" disabled={updateMutation.isPending}
                  className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                  {updateMutation.isPending ? 'Guardando...' : 'Guardar'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Generate Fixtures Modal — pide los 3 valores forzosamente */}
      {generateForTournament && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <h2 className="text-lg font-semibold mb-1">Generar Jornadas</h2>
            <p className="text-sm text-gray-600 mb-4">
              <span className="font-medium">{generateForTournament.name}</span> — definí cómo se jugarán todos los partidos del torneo.
            </p>
            <form
              onSubmit={(e) => {
                e.preventDefault()
                if (!generateForTournament) return
                setGeneratingId(generateForTournament.id)
                generateMutation.mutate({
                  tournamentId: generateForTournament.id,
                  startersPerTeam: genStarters,
                  substitutions: genSubs,
                  periodMinutes: genPeriod,
                  substitutesCount: genSubsCount,
                  requiresBackupGoalkeeper: genRequiresBackupGK,
                  minStaffCount: genMinStaff,
                })
              }}
              className="space-y-4"
            >
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Titulares por equipo *</label>
                <select required value={genStarters === null ? 'NULL' : String(genStarters)}
                  onChange={(e) => setGenStarters(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                  {STARTERS_OPTIONS.map(o => (
                    <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Sustituciones permitidas *</label>
                <select required value={genSubs} onChange={(e) => setGenSubs(e.target.value)}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                  {SUBS_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Duración por tiempo *</label>
                <select required value={genPeriod} onChange={(e) => setGenPeriod(parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                  {PERIOD_OPTIONS.map(p => <option key={p} value={p}>{p} min</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Suplentes en alineación *</label>
                <select required value={genSubsCount === null ? 'NULL' : String(genSubsCount)}
                  onChange={(e) => setGenSubsCount(e.target.value === 'NULL' ? null : parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                  {SUBSTITUTES_COUNT_OPTIONS.map(o => <option key={String(o.value)} value={o.value === null ? 'NULL' : o.value}>{o.label}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Mínimo cuerpo técnico *</label>
                <select required value={genMinStaff} onChange={(e) => setGenMinStaff(parseInt(e.target.value))}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                  {MIN_STAFF_OPTIONS.map(n => <option key={n} value={n}>{n}</option>)}
                </select>
              </div>
              <div>
                <label className="inline-flex items-center gap-2 cursor-pointer">
                  <input type="checkbox" checked={genRequiresBackupGK}
                    onChange={(e) => setGenRequiresBackupGK(e.target.checked)}
                    className="w-4 h-4 text-primary-600 rounded focus:ring-primary-500" />
                  <span className="text-sm text-gray-700">Portero suplente obligatorio</span>
                </label>
              </div>
              <p className="text-xs text-gray-500">
                Estos valores se aplican a TODOS los partidos generados. Después podés editarlos partido por partido.
              </p>
              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => setGenerateForTournament(null)}
                  className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                  Cancelar
                </button>
                <button type="submit" disabled={generateMutation.isPending}
                  className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                  {generateMutation.isPending ? 'Generando...' : 'Generar partidos'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Delete Confirm */}
      {deleteConfirmId && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-sm p-6">
            <h2 className="text-lg font-semibold mb-2">¿Eliminar torneo?</h2>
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
