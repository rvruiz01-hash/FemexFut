import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { tournamentsApi } from '../services/api'
import { Trophy, Calendar, BarChart3, Plus, Pencil, Trash2 } from 'lucide-react'
import { Link } from 'react-router-dom'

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

const formats = ['LEAGUE', 'KNOCKOUT', 'GROUP_STAGE']

export default function TournamentsPage() {
  const queryClient = useQueryClient()
  const [generatingId, setGeneratingId] = useState<string | null>(null)
  const [showForm, setShowForm] = useState(false)
  const [newName, setNewName] = useState('')
  const [newFormat, setNewFormat] = useState('LEAGUE')
  const [editTournament, setEditTournament] = useState<Tournament | null>(null)
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)

  const { data, isLoading } = useQuery({
    queryKey: ['tournaments'],
    queryFn: () => tournamentsApi.getAll(),
  })

  const createMutation = useMutation({
    mutationFn: (d: { name: string; format: string }) => tournamentsApi.create(d),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['tournaments'] })
      setShowForm(false)
      setNewName('')
      setNewFormat('LEAGUE')
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, d }: { id: string; d: { name: string; format: string } }) =>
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
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-gray-900">Torneos</h1>
        <button
          onClick={() => setShowForm(!showForm)}
          className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
        >
          <Plus size={20} />
          Nuevo Torneo
        </button>
      </div>

      {showForm && (
        <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
          <h2 className="text-lg font-semibold mb-4">Crear Torneo</h2>
          <form
            onSubmit={(e) => { e.preventDefault(); createMutation.mutate({ name: newName, format: newFormat }) }}
            className="flex gap-4 items-end"
          >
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
            <button type="submit" disabled={createMutation.isPending}
              className="bg-primary-600 hover:bg-primary-700 text-white px-6 py-2 rounded-lg transition-colors disabled:opacity-50">
              {createMutation.isPending ? 'Creando...' : 'Crear'}
            </button>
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
                  <button onClick={() => setEditTournament(t)}
                    className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg transition-colors ml-1">
                    <Pencil size={15} />
                  </button>
                  <button onClick={() => setDeleteConfirmId(t.id)}
                    className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg transition-colors">
                    <Trash2 size={15} />
                  </button>
                </div>
              </div>
              {t.startDate && <p className="text-sm text-gray-400 mb-3">Inicio: {t.startDate}</p>}

              <div className="flex gap-2 mt-4 pt-4 border-t border-gray-100">
                {t.status === 'DRAFT' && (
                  <button
                    onClick={() => { setGeneratingId(t.id); generateMutation.mutate(t.id) }}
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
                updateMutation.mutate({ id: editTournament.id, d: { name: editTournament.name, format: editTournament.format } })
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
