import { useQuery } from '@tanstack/react-query'
import { playersApi } from '../services/api'
import { Users } from 'lucide-react'

interface Player {
  id: string
  name: string
  teamId: string
  jerseyNumber: number | null
  position: string
  isActive: boolean
}

export default function PlayersPage() {
  const { data, isLoading } = useQuery({
    queryKey: ['players'],
    queryFn: () => playersApi.getAll(),
  })

  const players: Player[] = data?.data?.data ?? []

  const positionLabel: Record<string, string> = {
    GK: 'Portero', DEF: 'Defensa', MID: 'Mediocampista', FWD: 'Delantero'
  }

  return (
    <div>
      <h1 className="text-2xl font-bold text-gray-900 mb-6">Jugadores</h1>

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
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Posicion</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Estado</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {players.map((player) => (
                <tr key={player.id} className="hover:bg-gray-50">
                  <td className="px-6 py-4 text-sm font-medium text-gray-900">{player.jerseyNumber ?? '-'}</td>
                  <td className="px-6 py-4 text-sm text-gray-900">{player.name}</td>
                  <td className="px-6 py-4 text-sm text-gray-600">{positionLabel[player.position] ?? player.position}</td>
                  <td className="px-6 py-4">
                    <span className={`inline-flex px-2 py-1 text-xs font-medium rounded-full ${player.isActive ? 'bg-green-100 text-green-800' : 'bg-red-100 text-red-800'}`}>
                      {player.isActive ? 'Activo' : 'Inactivo'}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
