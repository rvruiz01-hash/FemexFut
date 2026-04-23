import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { playersApi, teamsApi } from '../services/api'
import { Plus, Users, Pencil, Trash2 } from 'lucide-react'

interface Player {
  id: string
  name: string
  teamId: string
  jerseyNumber: number | null
  position: string
  curp: string | null
  isActive: boolean
}

interface Team {
  id: string
  name: string
}

const positionLabel: Record<string, string> = {
  GK: 'Portero', DEF: 'Defensa', MID: 'Mediocampista', FWD: 'Delantero',
}
const positions = ['GK', 'DEF', 'MID', 'FWD']

export default function PlayersPage() {
  const queryClient = useQueryClient()
  const [showForm, setShowForm] = useState(false)
  const [editPlayer, setEditPlayer] = useState<Player | null>(null)
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)

  const [newName, setNewName] = useState('')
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

  const createMutation = useMutation({
    mutationFn: (d: { teamId: string; name: string; jerseyNumber?: number; position: string; curp?: string }) =>
      playersApi.create(d),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['players'] })
      setShowForm(false)
      setNewName(''); setNewTeamId(''); setNewPosition('MID'); setNewJersey(''); setNewCurp('')
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, d }: { id: string; d: { teamId: string; name: string; jerseyNumber?: number; position: string; curp?: string } }) =>
      playersApi.update(id, d),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['players'] })
      setEditPlayer(null)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => playersApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['players'] })
      setDeleteConfirmId(null)
    },
  })

  const players: Player[] = data?.data?.data ?? []
  const teams: Team[] = teamsData?.data?.data ?? []
  const teamName = (teamId: string) => teams.find(t => t.id === teamId)?.name ?? teamId.substring(0, 8)

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-gray-900">Jugadores</h1>
        <button
          onClick={() => setShowForm(!showForm)}
          className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
        >
          <Plus size={20} />
          Nuevo Jugador
        </button>
      </div>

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
              <label className="block text-sm font-medium text-gray-700 mb-1">Nombre completo</label>
              <input type="text" value={newName} onChange={e => setNewName(e.target.value)} required
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
            </div>
            <div>
              <label className="block text-sm font-medium text-gray-700 mb-1">Equipo</label>
              <select value={newTeamId} onChange={e => setNewTeamId(e.target.value)} required
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
                <option value="">Seleccioná equipo</option>
                {teams.map(t => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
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
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Posición</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Estado</th>
                <th className="px-6 py-3"></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {players.map((player) => (
                <tr key={player.id} className="hover:bg-gray-50">
                  <td className="px-6 py-4 text-sm font-medium text-gray-900">{player.jerseyNumber ?? '-'}</td>
                  <td className="px-6 py-4 text-sm text-gray-900">{player.name}</td>
                  <td className="px-6 py-4 text-sm text-gray-500">{teamName(player.teamId)}</td>
                  <td className="px-6 py-4 text-sm text-gray-600">{positionLabel[player.position] ?? player.position}</td>
                  <td className="px-6 py-4">
                    <span className={`inline-flex px-2 py-1 text-xs font-medium rounded-full ${player.isActive ? 'bg-green-100 text-green-800' : 'bg-red-100 text-red-800'}`}>
                      {player.isActive ? 'Activo' : 'Inactivo'}
                    </span>
                  </td>
                  <td className="px-6 py-4">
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
