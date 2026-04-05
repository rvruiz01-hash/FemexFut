import { useQuery } from '@tanstack/react-query'
import { teamsApi, playersApi, tournamentsApi, matchesApi } from '../services/api'
import { Shield, Users, Trophy, Swords } from 'lucide-react'

interface StatCardProps {
  title: string
  value: number | string
  icon: React.ElementType
  color: string
}

function StatCard({ title, value, icon: Icon, color }: StatCardProps) {
  return (
    <div className="bg-white rounded-xl shadow-sm p-6 flex items-center gap-4">
      <div className={`w-12 h-12 ${color} rounded-lg flex items-center justify-center`}>
        <Icon size={24} className="text-white" />
      </div>
      <div>
        <p className="text-sm text-gray-500">{title}</p>
        <p className="text-2xl font-bold text-gray-900">{value}</p>
      </div>
    </div>
  )
}

export default function DashboardPage() {
  const { data: teams } = useQuery({ queryKey: ['teams'], queryFn: () => teamsApi.getAll() })
  const { data: players } = useQuery({ queryKey: ['players'], queryFn: () => playersApi.getAll() })
  const { data: tournaments } = useQuery({ queryKey: ['tournaments'], queryFn: () => tournamentsApi.getAll() })
  const { data: matches } = useQuery({ queryKey: ['matches'], queryFn: () => matchesApi.getAll() })

  return (
    <div>
      <h1 className="text-2xl font-bold text-gray-900 mb-6">Dashboard</h1>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 mb-8">
        <StatCard
          title="Equipos"
          value={teams?.data?.data?.length ?? 0}
          icon={Shield}
          color="bg-blue-500"
        />
        <StatCard
          title="Jugadores"
          value={players?.data?.data?.length ?? 0}
          icon={Users}
          color="bg-green-500"
        />
        <StatCard
          title="Torneos"
          value={tournaments?.data?.data?.length ?? 0}
          icon={Trophy}
          color="bg-yellow-500"
        />
        <StatCard
          title="Partidos"
          value={matches?.data?.data?.length ?? 0}
          icon={Swords}
          color="bg-purple-500"
        />
      </div>

      <div className="bg-white rounded-xl shadow-sm p-6">
        <h2 className="text-lg font-semibold text-gray-900 mb-4">Bienvenido a FemexFut</h2>
        <p className="text-gray-600">
          Desde este panel puedes administrar tus ligas, equipos, jugadores, torneos y partidos.
          Selecciona una opcion del menu lateral para comenzar.
        </p>
      </div>
    </div>
  )
}
