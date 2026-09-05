import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { playersApi, teamsApi, tournamentsApi } from '../services/api'
import { Plus, Users, Pencil, Trash2 } from 'lucide-react'
import { useAuthStore } from '../store/authStore'

interface Player {
  id: string
  name: string
  teamId: string
  jerseyNumber: number | null
  position: string
  curp: string | null
}

interface Team {
  id: string
  name: string
  tournamentId: string
}

interface Tournament {
  id: string
  name: string
}

const positionLabel: Record<string, string> = {
  GK: 'Portero', DEF: 'Defensa', MID: 'Mediocampista', FWD: 'Delantero',
}
const positions = ['GK', 'DEF', 'MID', 'FWD']

export default function PlayersPage() {
  const queryClient = useQueryClient()
  const userRole = useAuthStore((s) => s.user?.role)
  // Admin (L1/L2/SUPER) y DT pueden gestionar jugadores. ARBITRO/VISOR sólo lectura.
  // El backend ya filtra: el DT sólo ve los players de SUS equipos, y el require
  // es por team — si intenta editar uno ajeno responde 403.
  const canMutate = userRole === 'ADMIN_L1' || userRole === 'ADMIN_L2' || userRole === 'SUPER_ADMIN' || userRole === 'DT'
  const [showForm, setShowForm] = useState(false)
  const [editPlayer, setEditPlayer] = useState<Player | null>(null)
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)
  // Filtros cascada: torneo → equipo. '' = "todos".
  const [filterTournamentId, setFilterTournamentId] = useState<string>('')
  const [filterTeamId, setFilterTeamId] = useState<string>('')

  const [newName, setNewName] = useState('')
  // Selección en dos pasos: primero el torneo, después el equipo de ese torneo.
  // Esto evita ambigüedad cuando un equipo se replicó en varios torneos.
  const [newTournamentId, setNewTournamentId] = useState('')
  const [newTeamId, setNewTeamId] = useState('')
  const [newPosition, setNewPosition] = useState('MID')
  const [newJersey, setNewJersey] = useState('')
  const [newCurp, setNewCurp] = useState('')

  const { data, isLoading } = useQuery({
    queryKey: ['players'],
    queryFn: () => playersApi.getAll(),
  })

  const { data: teamsData } = useQuery({
    queryKey: ['teams'],
    queryFn: () => teamsApi.getAll(),
  })

  const { data: tournamentsData } = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => tournamentsApi.getAll(),
  })

  // Helper: invalidar TODAS las vistas que dependen de la lista de jugadores
  // (lista global + detalle de cada equipo).
  const invalidatePlayerCaches = () => {
    queryClient.invalidateQueries({ queryKey: ['players'] })
    queryClient.invalidateQueries({ queryKey: ['teamPlayers'] })
  }

  const createMutation = useMutation({
    mutationFn: (d: { teamId: string; name: string; jerseyNumber?: number; position: string; curp?: string }) =>
      playersApi.create(d),
    onSuccess: () => {
      invalidatePlayerCaches()
      setShowForm(false)
      setNewName(''); setNewTournamentId(''); setNewTeamId(''); setNewPosition('MID'); setNewJersey(''); setNewCurp('')
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, d }: { id: string; d: { teamId: string; name: string; jerseyNumber?: number; position: string; curp?: string } }) =>
      playersApi.update(id, d),
    onSuccess: () => {
      invalidatePlayerCaches()
      setEditPlayer(null)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => playersApi.delete(id),
    onSuccess: () => {
      invalidatePlayerCaches()
      setDeleteConfirmId(null)
    },
  })

  const allPlayers: Player[] = data?.data?.data ?? []
  const teams: Team[] = teamsData?.data?.data ?? []
  const tournaments: Tournament[] = tournamentsData?.data?.data ?? []
  // Equipos disponibles en el filtro: si hay torneo seleccionado, solo los de
  // ese torneo; si no, todos.
  const teamsForFilter = filterTournamentId
    ? teams.filter(t => t.tournamentId === filterTournamentId)
    : teams
  // Filtrado client-side de la lista de jugadores.
  const players: Player[] = allPlayers.filter(p => {
    if (filterTeamId) return p.teamId === filterTeamId
    if (filterTournamentId) {
      const team = teams.find(t => t.id === p.teamId)
      return team?.tournamentId === filterTournamentId
    }
    return true
  })
  const tournamentNameById = Object.fromEntries(tournaments.map(t => [t.id, t.name]))
  const teamById = Object.fromEntries(teams.map(t => [t.id, t]))

  // Equipos disponibles en el form, filtrados por torneo seleccionado.
  const teamsForSelectedTournament = newTournamentId
    ? teams.filter(t => t.tournamentId === newTournamentId)
    : []

  // Para una row del listado: nombre del equipo + nombre del torneo.
  const teamLabel = (teamId: string) => {
    const t = teamById[teamId]
    if (!t) return teamId.substring(0, 8)
    const tour = tournamentNameById[t.tournamentId]
    return tour ? `${t.name}` : t.name
  }
  const tournamentLabelForTeam = (teamId: string) => {
    const t = teamById[teamId]
    return t ? (tournamentNameById[t.tournamentId] ?? '—') : '—'
  }

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-gray-900">Jugadores</h1>
        {canMutate && (
          <button
            onClick={() => setShowForm(!showForm)}
            className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
          >
            <Plus size={20} />
            Nuevo Jugador
          </button>
        )}
      </div>

      {tournaments.length > 0 && (
        <div className="flex flex-wrap gap-3 mb-4">
          <select
            value={filterTournamentId}
            onChange={(e) => { setFilterTournamentId(e.target.value); setFilterTeamId('') }}
            className="px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white text-sm"
          >
            <option value="">Todos los torneos</option>
            {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
          </select>
          <select
            value={filterTeamId}
            onChange={(e) => setFilterTeamId(e.target.value)}
            disabled={teamsForFilter.length === 0}
            className="px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white text-sm disabled:bg-gray-100"
          >
            <option value="">Todos los equipos</option>
            {teamsForFilter.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
          </select>
        </div>
      )}

      {showForm && (
        <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
          <h2 className="text-lg font-semibold mb-4">Registrar Jugador</h2>
          <form
            onSubmit={(e) => {
              e.preventDefault()
              createMutation.mutate({
                teamId: newTeamId, name: newName, position: newPosition,
                jerseyNumber: newJersey ? parseInt(newJersey) : undefined,
                curp: newCurp || undefined,
              })
            }}
            className="grid grid-cols-2 gap-4"
          >
            <div className="col-span-2 md:col-span-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">
                Torneo / Liga <span className="text-red-500">*</span>
              </label>
              <select value={newTournamentId}
                onChange={e => { setNewTournamentId(e.target.value); setNewTeamId('') }}
                required
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white">
                <option value="">Seleccioná torneo</option>
                {tournaments.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
            </div>
            <div className="col-span-2 md:col-span-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">
                Equipo <span className="text-red-500">*</span>
              </label>
              <select value={newTeamId} onChange={e => setNewTeamId(e.target.value)} required
                disabled={!newTournamentId}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none bg-white disabled:bg-gray-100">
                <option value="">{newTournamentId ? 'Seleccioná equipo' : 'Elegí torneo primero'}</option>
                {teamsForSelectedTournament.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
            </div>
            <div className="col-span-2">
              <label className="block text-sm font-medium text-gray-700 mb-1">Nombre completo</label>
              <input type="text" value={newName} onChange={e => setNewName(e.target.value)} required
                disabled={!newTeamId}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none disabled:bg-gray-100 disabled:cursor-not-allowed" />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Posición</label>
              <select value={newPosition} onChange={e => setNewPosition(e.target.value)}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                {positions.map(p => <option key={p} value={p}>{positionLabel[p]}</option>)}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Dorsal (opcional)</label>
              <input type="number" value={newJersey} onChange={e => setNewJersey(e.target.value)} min="1" max="99"
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">CURP (opcional)</label>
              <input type="text" value={newCurp} onChange={e => setNewCurp(e.target.value.toUpperCase())} maxLength={18}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
            </div>
            <div className="col-span-2 flex justify-end">
              <button type="submit" disabled={createMutation.isPending}
                className="bg-primary-600 hover:bg-primary-700 text-white px-6 py-2 rounded-lg transition-colors disabled:opacity-50">
                {createMutation.isPending ? 'Guardando...' : 'Guardar'}
              </button>
            </div>
          </form>
        </div>
      )}

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando jugadores...</div>
      ) : players.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Users size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay jugadores registrados</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl shadow-sm overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50">
              <tr>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">#</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Nombre</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Equipo</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Torneo</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Posición</th>
                <th className="px-6 py-3"></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {players.map((player) => (
                <tr key={player.id} className="hover:bg-gray-50">
                  <td className="px-6 py-4 text-sm font-medium text-gray-900">{player.jerseyNumber ?? '-'}</td>
                  <td className="px-6 py-4 text-sm text-gray-900">{player.name}</td>
                  <td className="px-6 py-4 text-sm text-gray-700">{teamLabel(player.teamId)}</td>
                  <td className="px-6 py-4 text-sm text-primary-700">{tournamentLabelForTeam(player.teamId)}</td>
                  <td className="px-6 py-4 text-sm text-gray-600">{positionLabel[player.position] ?? player.position}</td>
                  <td className="px-6 py-4">
                    {canMutate && (
                      <div className="flex gap-2 justify-end">
                        <button onClick={() => setEditPlayer(player)}
                          className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg transition-colors">
                          <Pencil size={15} />
                        </button>
                        <button onClick={() => setDeleteConfirmId(player.id)}
                          className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors">
                          <Trash2 size={15} />
                        </button>
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Edit Modal */}
      {editPlayer && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <h2 className="text-lg font-semibold mb-4">Editar Jugador</h2>
            <form
              onSubmit={(e) => {
                e.preventDefault()
                updateMutation.mutate({
                  id: editPlayer.id,
                  d: { teamId: editPlayer.teamId, name: editPlayer.name, position: editPlayer.position, jerseyNumber: editPlayer.jerseyNumber ?? undefined, curp: editPlayer.curp ?? undefined },
                })
              }}
              className="space-y-4"
            >
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
                <input type="text" value={editPlayer.name}
                  onChange={e => setEditPlayer({ ...editPlayer, name: e.target.value })} required
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
              </div>
              <div className="flex gap-3">
                <div className="flex-1">
                  <label className="block text-sm font-medium text-gray-700 mb-1">Posición</label>
                  <select value={editPlayer.position}
                    onChange={e => setEditPlayer({ ...editPlayer, position: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                    {positions.map(p => <option key={p} value={p}>{positionLabel[p]}</option>)}
                  </select>
                </div>
                <div className="w-24">
                  <label className="block text-sm font-medium text-gray-700 mb-1">Dorsal</label>
                  <input type="number" value={editPlayer.jerseyNumber ?? ''}
                    onChange={e => setEditPlayer({ ...editPlayer, jerseyNumber: e.target.value ? parseInt(e.target.value) : null })}
                    min="1" max="99"
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
                </div>
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">CURP (opcional)</label>
                <input type="text" value={editPlayer.curp ?? ''}
                  onChange={e => setEditPlayer({ ...editPlayer, curp: e.target.value.toUpperCase() || null })}
                  maxLength={18}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
              </div>
              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => setEditPlayer(null)}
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

      {/* Delete Confirm */}
      {deleteConfirmId && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-sm p-6">
            <h2 className="text-lg font-semibold mb-2">¿Eliminar jugador?</h2>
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
