import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { teamsApi } from '../services/api'
import { Plus, Shield } from 'lucide-react'

interface Team {
  id: string
  name: string
  shortName: string | null
  logoUrl: string | null
  isActive: boolean
}

export default function TeamsPage() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const [showForm, setShowForm] = useState(false)
  const [name, setName] = useState('')
  const [shortName, setShortName] = useState('')

  const { data, isLoading } = useQuery({
    queryKey: ['teams'],
    queryFn: () => teamsApi.getAll(),
  })

  const createMutation = useMutation({
    mutationFn: (data: { name: string; shortName?: string }) => teamsApi.create(data),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['teams'] })
      setShowForm(false)
      setName('')
      setShortName('')
    },
  })

  const teams: Team[] = data?.data?.data ?? []

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    createMutation.mutate({ name, shortName: shortName || undefined })
  }

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-bold text-gray-900">Equipos</h1>
        <button
          onClick={() => setShowForm(!showForm)}
          className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
        >
          <Plus size={20} />
          Nuevo Equipo
        </button>
      </div>

      {showForm && (
        <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
          <h2 className="text-lg font-semibold mb-4">Registrar Equipo</h2>
          <form onSubmit={handleSubmit} className="flex gap-4 items-end">
            <div className="flex-1">
              <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
              <input
                type="text" value={name} onChange={(e) => setName(e.target.value)} required
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                placeholder="Club America"
              />
            </div>
            <div className="w-32">
              <label className="block text-sm font-medium text-gray-700 mb-1">Abreviatura</label>
              <input
                type="text" value={shortName} onChange={(e) => setShortName(e.target.value)} maxLength={10}
                className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                placeholder="AME"
              />
            </div>
            <button type="submit" disabled={createMutation.isPending}
              className="bg-primary-600 hover:bg-primary-700 text-white px-6 py-2 rounded-lg transition-colors disabled:opacity-50">
              {createMutation.isPending ? 'Guardando...' : 'Guardar'}
            </button>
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
            <div key={team.id} onClick={() => navigate(`/teams/${team.id}`)} className="bg-white rounded-xl shadow-sm p-5 flex items-center gap-4 hover:shadow-md transition-shadow cursor-pointer">
              <div className="w-12 h-12 bg-primary-100 rounded-full flex items-center justify-center">
                <Shield size={24} className="text-primary-600" />
              </div>
              <div>
                <h3 className="font-semibold text-gray-900">{team.name}</h3>
                {team.shortName && <p className="text-sm text-gray-500">{team.shortName}</p>}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
