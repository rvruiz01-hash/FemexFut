import { Outlet, Link, useLocation, useNavigate } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { useAuthStore } from '../store/authStore'
import {
  LayoutDashboard, Users, Trophy, Swords, Shield, LogOut, BarChart3, Building2, Eye, X, UserCog, Ban,
} from 'lucide-react'

const adminNav = [
  { path: '/', label: 'Dashboard', icon: LayoutDashboard },
  { path: '/teams', label: 'Equipos', icon: Shield },
  { path: '/players', label: 'Jugadores', icon: Users },
  { path: '/tournaments', label: 'Torneos', icon: Trophy },
  { path: '/matches', label: 'Partidos', icon: Swords },
  { path: '/standings', label: 'Posiciones', icon: BarChart3 },
  { path: '/users', label: 'Usuarios', icon: UserCog },
  { path: '/suspensions', label: 'Sanciones', icon: Ban },
]

const dtNav = [
  { path: '/teams', label: 'Mis Equipos', icon: Shield },
  { path: '/players', label: 'Jugadores', icon: Users },
  { path: '/matches', label: 'Mis Partidos', icon: Swords },
  { path: '/standings', label: 'Posiciones', icon: BarChart3 },
]

const arbitroNav = [
  { path: '/matches', label: 'Partidos', icon: Swords },
  { path: '/standings', label: 'Posiciones', icon: BarChart3 },
]

const visorNav = [
  { path: '/tournaments', label: 'Torneos', icon: Trophy },
  { path: '/matches', label: 'Partidos', icon: Swords },
  { path: '/standings', label: 'Posiciones', icon: BarChart3 },
]

const superAdminNav = [
  { path: '/organizations', label: 'Organizaciones', icon: Building2 },
]

export default function Layout() {
  const location = useLocation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { user, impersonation, logout, stopImpersonation } = useAuthStore()

  const isSuper = user?.role === 'SUPER_ADMIN'
  // Resolver menú por rol:
  //  - Super admin sin impersonar → sólo Organizaciones
  //  - Super admin impersonando o L1/L2 → menú admin completo
  //  - DT/ARBITRO/VISOR → menú reducido para su rol
  const navItems = (() => {
    if (isSuper && !impersonation) return superAdminNav
    if (isSuper || user?.role === 'ADMIN_L1' || user?.role === 'ADMIN_L2') return adminNav
    if (user?.role === 'DT') return dtNav
    if (user?.role === 'ARBITRO') return arbitroNav
    if (user?.role === 'VISOR') return visorNav
    return adminNav
  })()

  const handleStopImpersonation = () => {
    // Limpiar el cache para que los datos de la org impersonada no
    // contaminen la vista de super admin ni la próxima org que se elija.
    queryClient.clear()
    stopImpersonation()
    navigate('/organizations')
  }

  return (
    <div className="flex h-screen bg-gray-100">
      {/* Sidebar */}
      <aside className="w-64 bg-primary-900 text-white flex flex-col">
        <div className="p-6 border-b border-primary-800">
          <h1 className="text-2xl font-bold">FemexFut</h1>
          <p className="text-primary-300 text-sm mt-1">
            {isSuper ? 'Super Admin' : 'Panel Administrativo'}
          </p>
        </div>

        <nav className="flex-1 p-4 space-y-1">
          {navItems.map(({ path, label, icon: Icon }) => {
            const isActive = location.pathname === path
            return (
              <Link
                key={path}
                to={path}
                className={`flex items-center gap-3 px-4 py-3 rounded-lg transition-colors ${
                  isActive
                    ? 'bg-primary-700 text-white'
                    : 'text-primary-200 hover:bg-primary-800 hover:text-white'
                }`}
              >
                <Icon size={20} />
                <span>{label}</span>
              </Link>
            )
          })}

          {/* Atajo para super admin que está impersonando: volver a la lista de orgs */}
          {isSuper && impersonation && (
            <Link
              to="/organizations"
              className="flex items-center gap-3 px-4 py-3 rounded-lg text-primary-200 hover:bg-primary-800 hover:text-white mt-4 border-t border-primary-800 pt-4"
            >
              <Building2 size={20} />
              <span>Organizaciones</span>
            </Link>
          )}
        </nav>

        <div className="p-4 border-t border-primary-800">
          {/* Click en el nombre/avatar abre el perfil del user (cambio de pass). */}
          <Link
            to="/profile"
            className="flex items-center gap-3 mb-3 -mx-2 px-2 py-1 rounded-lg hover:bg-primary-800 transition-colors"
            title="Mi perfil"
          >
            <div className="w-8 h-8 bg-primary-600 rounded-full flex items-center justify-center text-sm font-bold">
              {user?.name?.charAt(0).toUpperCase()}
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-sm font-medium truncate">{user?.name}</p>
              <p className="text-xs text-primary-300 truncate">{user?.role}</p>
            </div>
          </Link>
          <button
            onClick={() => {
              // Limpiar el cache antes del logout: si después se loguea otro
              // usuario (mismo o distinto rol), no debe ver datos del anterior.
              queryClient.clear()
              logout()
            }}
            className="flex items-center gap-2 text-primary-300 hover:text-white text-sm w-full px-2 py-1 rounded transition-colors"
          >
            <LogOut size={16} />
            <span>Cerrar Sesion</span>
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <main className="flex-1 overflow-auto flex flex-col">
        {/* Banner de impersonación — sólo si super admin viendo como L1 */}
        {impersonation && (
          <div className="bg-amber-400 text-amber-950 px-6 py-3 flex items-center justify-between border-b border-amber-500">
            <div className="flex items-center gap-3">
              <Eye size={18} />
              <span className="font-medium">
                Viendo como: <span className="font-bold">{impersonation.organizationName}</span>
              </span>
            </div>
            <button
              onClick={handleStopImpersonation}
              className="flex items-center gap-2 bg-amber-950 text-amber-50 px-3 py-1.5 rounded-lg hover:bg-amber-900 transition-colors text-sm font-medium"
            >
              <X size={16} />
              Volver a Super Admin
            </button>
          </div>
        )}

        <div className="p-8 flex-1">
          <Outlet />
        </div>
      </main>
    </div>
  )
}
