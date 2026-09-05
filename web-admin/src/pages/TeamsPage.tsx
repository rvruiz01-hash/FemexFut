import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { teamsApi, tournamentsApi, usersApi, type TeamPayload } from '../services/api'
import { Plus, Shield, Pencil, Trash2, Trophy, UserCircle, Copy } from 'lucide-react'
import { useAuthStore } from '../store/authStore'

interface Team {
  id: string
  name: string
  shortName: string | null
  logoUrl: string | null
  tournamentId: string
  dtUserId: string | null
  dtName: string | null
}

interface Tournament {
  id: string
  name: string
}

interface ManagedUser {
  id: string
  name: string
  email: string
  role: string
  isActive: boolean
}

const NO_DT = '__NONE__'  // sentinela para "Sin DT" en el <select>

export default function TeamsPage() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const userRole = useAuthStore((s) => s.user?.role)
  // Sólo full admins (L1/L2/SUPER impersonando) pueden crear/editar/eliminar equipos.
  const isAdmin = userRole === 'ADMIN_L1' || userRole === 'ADMIN_L2' || userRole === 'SUPER_ADMIN'
  const [showForm, setShowForm] = useState(false)
  const [name, setName] = useState('')
  const [shortName, setShortName] = useState('')
  const [tournamentId, setTournamentId] = useState('')
  const [dtUserId, setDtUserId] = useState<string>(NO_DT)
  const [editTeam, setEditTeam] = useState<Team | null>(null)
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)
  const [replicateTeam, setReplicateTeam] = useState<Team | null>(null)
  const [replicateTargetId, setReplicateTargetId] = useState<string>('')
  const [replicateError, setReplicateError] = useState<string | null>(null)
  // Filtro por torneo aplicado al listado (cliente). '' = todos.
  const [filterTournamentId, setFilterTournamentId] = useState<string>('')

  const { data: teamsData, isLoading } = useQuery({
    queryKey: ['teams'],
    queryFn: () => teamsApi.getAll(),
  })

  const { data: tournamentsData } = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => tournamentsApi.getAll(),
  })

  const { data: usersData } = useQuery({
    queryKey: ['admin-users'],
    queryFn: () => usersApi.getAll(),
    enabled: isAdmin, // sólo admin necesita el listado de DTs para el form
  })

  const allTeams: Team[] = teamsData?.data?.data ?? []
  const teams: Team[] = filterTournamentId
    ? allTeams.filter(t => t.tournamentId === filterTournamentId)
    : allTeams
  const tournaments: Tournament[] = tournamentsData?.data?.data ?? []
  const allUsers: ManagedUser[] = usersData?.data?.data ?? []
  const dts = allUsers.filter(u => u.role === 'DT' && u.isActive)

  const tournamentNameById = Object.fromEntries(tournaments.map(t => [t.id, t.name]))

  // Convierte el sentinela del <select> al valor que espera la API.
  const dtForApi = (val: string) => (val === NO_DT || val === '' ? null : val)

  const createMutation = useMutation({
    mutationFn: (data: TeamPayload) => teamsApi.create(data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['teams'] })
      setShowForm(false)
      setName(''); setShortName(''); setTournamentId(''); setDtUserId(NO_DT)
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, data }: { id: string; data: TeamPayload }) => teamsApi.update(id, data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['teams'] })
      setEditTeam(null)
    },
  })

  const replicateMutation = useMutation({
    mutationFn: ({ id, targetTournamentId }: { id: string; targetTournamentId: string }) =>
      teamsApi.replicate(id, targetTournamentId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['teams'] })
      queryClient.invalidateQueries({ queryKey: ['players'] })
      setReplicateTeam(null)
      setReplicateTargetId('')
      setReplicateError(null)
    },
    onError: (err: any) => {
      const data = err?.response?.data
      const msg = data?.message || data?.error || err?.message || 'Error al replicar el equipo'
      setReplicateError(msg)
    },
  })

  const openReplicate = (team: Team) => {
    setReplicateTeam(team)
    const firstOther = tournaments.find(t => t.id !== team.tournamentId)
    setReplicateTargetId(firstOther?.id ?? '')
    setReplicateError(null)
  }

  const deleteMutation = useMutation({
    mutationFn: (id: string) => teamsApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['teams'] })
      setDeleteConfirmId(null)
    },
  })

  const openCreate = () => {
    setShowForm(!showForm)
    if (tournaments.length > 0 && !tournamentId) setTournamentId(tournaments[0].id)
  }

  return (
    <div>
      <div className="flex items-center justify-between mb-6 gap-3 flex-wrap">
        <h1 className="text-2xl font-bold text-gray-900">{userRole === 'DT' ? 'Mis Equipos' : 'Equipos'}</h1>
        <div className="flex items-center gap-3">
          {tournaments.length > 0 && (
            <select
              value={filterTournamentId}
              onChange={(e) => setFilterTournamentId(e.target.value)}
              className="px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white text-sm"
            >
              <option value="">Todos los torneos</option>
              {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
            </select>
          )}
        {isAdmin && (
          <button
            onClick={openCreate}
            disabled={tournaments.length === 0}
            title={tournaments.length === 0 ? 'Primero creá un torneo' : ''}
            className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          >
            <Plus size={20} />
            Nuevo Equipo
          </button>
        )}
        </div>
      </div>

      {tournaments.length === 0 && (
        <div className="bg-amber-50 border border-amber-200 rounded-lg p-4 mb-4 flex items-start gap-3">
          <Trophy className="text-amber-600 flex-shrink-0 mt-0.5" size={20} />
          <div>
            <p className="text-sm font-medium text-amber-900">Necesitás un torneo primero</p>
            <p className="text-sm text-amber-800 mt-1">
              Cada equipo pertenece a un torneo. Creá uno en{' '}
              <a href="/tournaments" className="underline font-medium">Torneos</a> y volvé acá.
            </p>
          </div>
        </div>
      )}

      {dts.length === 0 && tournaments.length > 0 && (
        <div className="bg-blue-50 border border-blue-200 rounded-lg p-3 mb-4 text-sm text-blue-900">
          💡 Aún no creaste DTs. Podés crear el equipo sin DT y asignarlo después, o crear un DT en{' '}
          <a href="/users" className="underline font-medium">Usuarios</a>.
        </div>
      )}

      {showForm && (
        <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
          <h2 className="text-lg font-semibold mb-4">Registrar Equipo</h2>
          <form
            onSubmit={(e) => {
              e.preventDefault()
              createMutation.mutate({
                tournamentId,
                name,
                shortName: shortName || undefined,
                dtUserId: dtForApi(dtUserId),
              })
            }}
            className="grid grid-cols-1 md:grid-cols-12 gap-4 items-end"
          >
            <div className="md:col-span-3">
              <label className="block text-sm font-medium text-gray-700 mb-1">Torneo</label>
              <select required value={tournamentId} onChange={(e) => setTournamentId(e.target.value)}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                <option value="" disabled>Seleccioná un torneo</option>
                {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
            </div>
            <div className="md:col-span-3">
              <label className="block text-sm font-medium text-gray-700 mb-1">Director Técnico</label>
              <select value={dtUserId} onChange={(e) => setDtUserId(e.target.value)}
                disabled={dts.length === 0}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white disabled:bg-gray-100">
                <option value={NO_DT}>— Sin DT —</option>
                {dts.map(d => <option key={d.id} value={d.id}>{d.name}</option>)}
              </select>
            </div>
            <div className="md:col-span-3">
              <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
              <input type="text" value={name} onChange={(e) => setName(e.target.value)} required
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                placeholder="Club America" />
            </div>
            <div className="md:col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Abreviatura</label>
              <input type="text" value={shortName} onChange={(e) => setShortName(e.target.value.toUpperCase())} maxLength={5}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                placeholder="AME" />
            </div>
            <div className="md:col-span-1">
              <button type="submit" disabled={createMutation.isPending || !tournamentId}
                className="w-full bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors disabled:opacity-50">
                {createMutation.isPending ? '...' : 'OK'}
              </button>
            </div>
          </form>
        </div>
      )}

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando equipos...</div>
      ) : teams.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Shield size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay equipos registrados</p>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {teams.map((team) => (
            <div key={team.id} className="bg-white rounded-xl shadow-sm p-5 hover:shadow-md transition-shadow">
              <div className="flex items-start gap-3">
                <div
                  className="w-12 h-12 bg-primary-100 rounded-full flex items-center justify-center cursor-pointer flex-shrink-0"
                  onClick={() => navigate(`/teams/${team.id}`)}
                >
                  <Shield size={24} className="text-primary-600" />
                </div>
                <div className="flex-1 min-w-0 cursor-pointer" onClick={() => navigate(`/teams/${team.id}`)}>
                  <h3 className="font-semibold text-gray-900 truncate">{team.name}</h3>
                  <p className="text-xs text-gray-500 truncate">
                    {team.shortName && <span className="font-mono mr-2">{team.shortName}</span>}
                    <span className="text-primary-600">
                      {tournamentNameById[team.tournamentId] ?? '—'}
                    </span>
                  </p>
                </div>
                {isAdmin && (
                  <div className="flex gap-1 flex-shrink-0">
                    <button
                      onClick={() => openReplicate(team)}
                      className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg transition-colors"
                      title="Replicar a otro torneo"
                    >
                      <Copy size={16} />
                    </button>
                    <button
                      onClick={() => setEditTeam(team)}
                      className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg transition-colors"
                      title="Editar"
                    >
                      <Pencil size={16} />
                    </button>
                    <button
                      onClick={() => setDeleteConfirmId(team.id)}
                      className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors"
                      title="Eliminar"
                    >
                      <Trash2 size={16} />
                    </button>
                  </div>
                )}
              </div>
              <div className="mt-3 pt-3 border-t border-gray-100 flex items-center gap-2 text-sm">
                <UserCircle size={16} className={team.dtName ? 'text-primary-500' : 'text-gray-300'} />
                {team.dtName ? (
                  <span className="text-gray-700"><span className="text-gray-500">DT:</span> {team.dtName}</span>
                ) : (
                  <span className="text-gray-400 italic">Sin DT asignado</span>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Edit Modal */}
      {editTeam && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <h2 className="text-lg font-semibold mb-4">Editar Equipo</h2>
            <form
              onSubmit={(e) => {
                e.preventDefault()
                updateMutation.mutate({
                  id: editTeam.id,
                  data: {
                    tournamentId: editTeam.tournamentId,
                    name: editTeam.name,
                    shortName: editTeam.shortName || undefined,
                    dtUserId: dtForApi(editTeam.dtUserId ?? NO_DT),
                  },
                })
              }}
              className="space-y-4"
            >
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Torneo</label>
                <select required value={editTeam.tournamentId}
                  onChange={(e) => setEditTeam({ ...editTeam, tournamentId: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                  {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Director Técnico</label>
                <select value={editTeam.dtUserId ?? NO_DT}
                  onChange={(e) => setEditTeam({ ...editTeam, dtUserId: e.target.value === NO_DT ? null : e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                  <option value={NO_DT}>— Sin DT —</option>
                  {dts.map(d => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
                <input
                  type="text" value={editTeam.name}
                  onChange={(e) => setEditTeam({ ...editTeam, name: e.target.value })}
                  required
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Abreviatura (máx 5)</label>
                <input
                  type="text" value={editTeam.shortName ?? ''}
                  onChange={(e) => setEditTeam({ ...editTeam, shortName: e.target.value.toUpperCase() || null })}
                  maxLength={5}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                />
              </div>
              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => setEditTeam(null)}
                  className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                  Cancelar
                </button>
                <button type="submit" disabled={updateMutation.isPending}
                  className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                  {updateMutation.isPending ? 'Guardando...' : 'Guardar'}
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
            <h2 className="text-lg font-semibold mb-2">¿Eliminar equipo?</h2>
            <p className="text-gray-500 text-sm mb-6">Esta acción no se puede deshacer.</p>
            <div className="flex gap-3">
              <button onClick={() => setDeleteConfirmId(null)}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                Cancelar
              </button>
              <button
                onClick={() => deleteMutation.mutate(deleteConfirmId)}
                disabled={deleteMutation.isPending}
                className="flex-1 bg-red-600 text-white py-2 rounded-lg hover:bg-red-700 disabled:opacity-50 text-sm font-medium">
                {deleteMutation.isPending ? 'Eliminando...' : 'Eliminar'}
              </button>
            </div>
          </div>
        </div>
      )}
      {/* Replicate Modal */}
      {replicateTeam && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <h2 className="text-lg font-semibold mb-2">Replicar equipo</h2>
            <p className="text-sm text-gray-600 mb-1">
              Se duplicará el equipo <span className="font-medium">{replicateTeam.name}</span> junto con sus jugadores y DT en el torneo seleccionado. El equipo original no se modifica.
            </p>
            <p className="text-xs text-gray-500 mb-4">
              Origen: {tournamentNameById[replicateTeam.tournamentId] ?? '—'}
            </p>
            {(() => {
              // Mostramos TODOS los torneos posibles (excepto el origen).
              // Los que ya tienen un equipo con el mismo nombre se ven
              // deshabilitados con una etiqueta — así queda claro por qué
              // y el user ve cuántos quedan disponibles.
              const sourceNameLower = replicateTeam.name.toLowerCase()
              const tournamentsWithDup = new Set(
                allTeams
                  .filter(t => t.name.toLowerCase() === sourceNameLower)
                  .map(t => t.tournamentId)
              )
              const candidates = tournaments.filter(t => t.id !== replicateTeam.tournamentId)
              const available = candidates.filter(t => !tournamentsWithDup.has(t.id))

              if (candidates.length === 0) {
                return (
                  <div className="bg-amber-50 border border-amber-200 rounded-lg p-3 text-sm text-amber-900 mb-4">
                    No hay otros torneos. Creá un torneo destino primero.
                  </div>
                )
              }
              if (available.length === 0) {
                return (
                  <div className="bg-amber-50 border border-amber-200 rounded-lg p-3 text-sm text-amber-900 mb-4">
                    El equipo "{replicateTeam.name}" ya existe en todos los demás torneos.
                  </div>
                )
              }
              return (
                <div className="mb-4">
                  <label className="block text-sm font-medium text-gray-700 mb-1">Torneo destino</label>
                  <select
                    value={available.some(t => t.id === replicateTargetId) ? replicateTargetId : (available[0]?.id ?? '')}
                    onChange={(e) => { setReplicateTargetId(e.target.value); setReplicateError(null) }}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white"
                  >
                    {/* Disponibles primero */}
                    {available.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
                    {/* Bloqueados (ya existe el equipo ahí) — visibles pero disabled */}
                    {candidates.filter(t => tournamentsWithDup.has(t.id)).map(t => (
                      <option key={t.id} value={t.id} disabled>{t.name} (ya tiene "{replicateTeam.name}")</option>
                    ))}
                  </select>
                  <p className="text-xs text-gray-500 mt-1">
                    {available.length} disponible{available.length !== 1 ? 's' : ''} · {tournamentsWithDup.size > 0 && `${tournamentsWithDup.size - (tournamentsWithDup.has(replicateTeam.tournamentId) ? 1 : 0)} ya tienen este equipo`}
                  </p>
                </div>
              )
            })()}
            {replicateError && (
              <div className="bg-red-50 border border-red-200 rounded-lg p-3 text-sm text-red-800 mb-4">
                {replicateError}
              </div>
            )}
            <div className="flex gap-3">
              <button
                onClick={() => { setReplicateTeam(null); setReplicateError(null) }}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium"
              >
                Cancelar
              </button>
              <button
                onClick={() => {
                  if (!replicateTargetId) return
                  replicateMutation.mutate({ id: replicateTeam.id, targetTournamentId: replicateTargetId })
                }}
                disabled={replicateMutation.isPending || !replicateTargetId}
                className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium"
              >
                {replicateMutation.isPending ? 'Replicando...' : 'Replicar'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
