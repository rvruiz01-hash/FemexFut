import { useQuery } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { dashboardApi } from '../services/api'
import {
  Shield,
  Users,
  Trophy,
  Swords,
  Calendar,
  CheckCircle2,
  AlertTriangle,
  Goal,
} from 'lucide-react'

interface DashboardStats {
  teams: number
  players: number
  tournaments: number
  matches: number
}

interface DashboardMatchSummary {
  id: string
  matchDate: string
  matchday: number | null
  tournamentName: string
  homeTeamName: string
  awayTeamName: string
  homeScore: number
  awayScore: number
  status: string
}

interface TopScorer {
  playerId: string
  playerName: string
  teamName: string
  goals: number
}

interface DashboardAlert {
  type: 'TEAMS_WITHOUT_DT' | 'MATCHES_WITHOUT_REFEREE' | string
  message: string
  count: number
}

interface DashboardOverview {
  stats: DashboardStats
  upcomingMatches: DashboardMatchSummary[]
  recentResults: DashboardMatchSummary[]
  topScorers: TopScorer[]
  alerts: DashboardAlert[]
}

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

function formatMatchDate(iso: string): string {
  try {
    const d = new Date(iso)
    return d.toLocaleString('es-MX', {
      day: '2-digit',
      month: 'short',
      hour: '2-digit',
      minute: '2-digit',
    })
  } catch {
    return iso
  }
}

function MatchCard({ match, showScore }: { match: DashboardMatchSummary; showScore: boolean }) {
  return (
    <div className="border border-gray-100 rounded-lg p-3 hover:bg-gray-50 transition">
      <div className="flex items-center justify-between mb-1">
        <p className="text-xs text-gray-500">{match.tournamentName}</p>
        <p className="text-xs text-gray-500">{formatMatchDate(match.matchDate)}</p>
      </div>
      <div className="flex items-center justify-between">
        <span className="font-medium text-gray-900 truncate flex-1">{match.homeTeamName}</span>
        <span className="mx-3 font-bold text-gray-700">
          {showScore ? `${match.homeScore} - ${match.awayScore}` : '— vs —'}
        </span>
        <span className="font-medium text-gray-900 truncate flex-1 text-right">
          {match.awayTeamName}
        </span>
      </div>
      {showScore && (
        <div className="mt-2 flex justify-end">
          <span className="inline-flex items-center gap-1 text-xs text-green-700 bg-green-50 px-2 py-0.5 rounded">
            <CheckCircle2 size={12} /> Finalizado
          </span>
        </div>
      )}
    </div>
  )
}

const MEDAL = ['🥇', '🥈', '🥉']

export default function DashboardPage() {
  const navigate = useNavigate()
  const { data, isLoading } = useQuery({
    queryKey: ['dashboard-overview'],
    queryFn: () => dashboardApi.getOverview(),
  })

  const overview: DashboardOverview | undefined = data?.data?.data

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-20">
        <div className="text-gray-500">Cargando dashboard...</div>
      </div>
    )
  }

  if (!overview) {
    return (
      <div className="bg-white rounded-xl shadow-sm p-10 text-center">
        <h2 className="text-lg font-semibold text-gray-900 mb-2">Bienvenido a FemexFut</h2>
        <p className="text-gray-600 mb-4">Aún no hay datos para mostrar.</p>
        <button
          onClick={() => navigate('/tournaments')}
          className="bg-blue-600 text-white px-4 py-2 rounded-lg hover:bg-blue-700"
        >
          Crear primer torneo
        </button>
      </div>
    )
  }

  const { stats, upcomingMatches, recentResults, topScorers, alerts } = overview
  const empty =
    stats.teams === 0 && stats.players === 0 && stats.tournaments === 0 && stats.matches === 0

  if (empty) {
    return (
      <div>
        <h1 className="text-2xl font-bold text-gray-900 mb-6">Dashboard</h1>
        <div className="bg-white rounded-xl shadow-sm p-10 text-center">
          <Trophy size={48} className="mx-auto text-yellow-500 mb-3" />
          <h2 className="text-lg font-semibold text-gray-900 mb-2">Tu liga está vacía</h2>
          <p className="text-gray-600 mb-4">
            Empezá creando tu primer torneo y agregando equipos.
          </p>
          <div className="flex gap-3 justify-center">
            <button
              onClick={() => navigate('/tournaments')}
              className="bg-blue-600 text-white px-4 py-2 rounded-lg hover:bg-blue-700"
            >
              Crear torneo
            </button>
            <button
              onClick={() => navigate('/teams')}
              className="bg-gray-100 text-gray-800 px-4 py-2 rounded-lg hover:bg-gray-200"
            >
              Crear equipo
            </button>
          </div>
        </div>
      </div>
    )
  }

  const handleAlertClick = (alert: DashboardAlert) => {
    if (alert.type === 'TEAMS_WITHOUT_DT') navigate('/teams')
    else if (alert.type === 'MATCHES_WITHOUT_REFEREE') navigate('/matches')
  }

  return (
    <div>
      <h1 className="text-2xl font-bold text-gray-900 mb-6">Dashboard</h1>

      {/* Alerts */}
      {alerts.length > 0 && (
        <div className="space-y-2 mb-6">
          {alerts.map((alert) => (
            <button
              key={alert.type}
              onClick={() => handleAlertClick(alert)}
              className="w-full flex items-center gap-3 bg-amber-50 border border-amber-200 text-amber-900 rounded-lg px-4 py-3 hover:bg-amber-100 transition text-left"
            >
              <AlertTriangle size={20} className="text-amber-600 flex-shrink-0" />
              <span className="flex-1 text-sm font-medium">{alert.message}</span>
              <span className="text-xs text-amber-700">Revisar →</span>
            </button>
          ))}
        </div>
      )}

      {/* Stat cards */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 mb-8">
        <StatCard title="Equipos" value={stats.teams} icon={Shield} color="bg-blue-500" />
        <StatCard title="Jugadores" value={stats.players} icon={Users} color="bg-green-500" />
        <StatCard title="Torneos" value={stats.tournaments} icon={Trophy} color="bg-yellow-500" />
        <StatCard title="Partidos" value={stats.matches} icon={Swords} color="bg-purple-500" />
      </div>

      {/* Upcoming + Recent */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 mb-6">
        <div className="bg-white rounded-xl shadow-sm p-6">
          <div className="flex items-center gap-2 mb-4">
            <Calendar size={20} className="text-blue-600" />
            <h2 className="text-lg font-semibold text-gray-900">Próximos partidos</h2>
          </div>
          {upcomingMatches.length === 0 ? (
            <p className="text-sm text-gray-500">No hay partidos programados.</p>
          ) : (
            <div className="space-y-2">
              {upcomingMatches.map((m) => (
                <MatchCard key={m.id} match={m} showScore={false} />
              ))}
            </div>
          )}
        </div>

        <div className="bg-white rounded-xl shadow-sm p-6">
          <div className="flex items-center gap-2 mb-4">
            <CheckCircle2 size={20} className="text-green-600" />
            <h2 className="text-lg font-semibold text-gray-900">Últimos resultados</h2>
          </div>
          {recentResults.length === 0 ? (
            <p className="text-sm text-gray-500">Aún no hay resultados.</p>
          ) : (
            <div className="space-y-2">
              {recentResults.map((m) => (
                <MatchCard key={m.id} match={m} showScore={true} />
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Top scorers */}
      <div className="bg-white rounded-xl shadow-sm p-6">
        <div className="flex items-center gap-2 mb-4">
          <Goal size={20} className="text-purple-600" />
          <h2 className="text-lg font-semibold text-gray-900">Goleadores</h2>
        </div>
        {topScorers.length === 0 ? (
          <p className="text-sm text-gray-500">Sin goles registrados aún.</p>
        ) : (
          <ol className="space-y-2">
            {topScorers.map((s, i) => (
              <li
                key={s.playerId}
                className="flex items-center justify-between border-b border-gray-100 pb-2 last:border-0"
              >
                <div className="flex items-center gap-3">
                  <span className="text-lg w-6 text-center">{MEDAL[i] ?? `${i + 1}.`}</span>
                  <div>
                    <p className="font-medium text-gray-900">{s.playerName}</p>
                    <p className="text-xs text-gray-500">{s.teamName}</p>
                  </div>
                </div>
                <span className="font-bold text-gray-900">
                  {s.goals} {s.goals === 1 ? 'gol' : 'goles'}
                </span>
              </li>
            ))}
          </ol>
        )}
      </div>
    </div>
  )
}
