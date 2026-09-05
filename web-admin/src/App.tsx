import { Routes, Route, Navigate } from 'react-router-dom'
import { useAuthStore } from './store/authStore'
import Layout from './components/Layout'
import LoginPage from './pages/LoginPage'
import DashboardPage from './pages/DashboardPage'
import TeamsPage from './pages/TeamsPage'
import TeamDetailPage from './pages/TeamDetailPage'
import PlayersPage from './pages/PlayersPage'
import TournamentsPage from './pages/TournamentsPage'
import MatchesPage from './pages/MatchesPage'
import MatchLineupPage from './pages/MatchLineupPage'
import RefereeSheetPage from './pages/RefereeSheetPage'
import StandingsPage from './pages/StandingsPage'
import OrganizationsPage from './pages/OrganizationsPage'
import UsersPage from './pages/UsersPage'
import SuspensionsPage from './pages/SuspensionsPage'
import ProfilePage from './pages/ProfilePage'

function PrivateRoute({ children }: { children: React.ReactNode }) {
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated)
  return isAuthenticated ? <>{children}</> : <Navigate to="/login" />
}

/**
 * Bloquea rutas tenant-scoped cuando el usuario es SUPER_ADMIN sin impersonar.
 * Si entra a /teams sin haber elegido org → redirect a /organizations.
 * Si está impersonando o no es super admin → renderiza normal.
 */
function TenantRoute({ children }: { children: React.ReactNode }) {
  const user = useAuthStore((s) => s.user)
  const impersonation = useAuthStore((s) => s.impersonation)
  if (user?.role === 'SUPER_ADMIN' && !impersonation) {
    return <Navigate to="/organizations" replace />
  }
  return <>{children}</>
}

/**
 * Bloquea /organizations a cualquier usuario que no sea SUPER_ADMIN.
 */
function SuperAdminRoute({ children }: { children: React.ReactNode }) {
  const user = useAuthStore((s) => s.user)
  if (user?.role !== 'SUPER_ADMIN') {
    return <Navigate to="/" replace />
  }
  return <>{children}</>
}

/**
 * Helper: a dónde mandamos a un user que no tiene permiso para la ruta actual.
 * Usa el mismo mapping que el LoginPage.
 */
function homeForRole(role: string | undefined): string {
  switch (role) {
    case 'SUPER_ADMIN': return '/organizations'
    case 'DT': return '/teams'
    case 'ARBITRO': return '/matches'
    case 'VISOR': return '/tournaments'
    default: return '/'
  }
}

/**
 * Bloquea rutas reservadas a admins (L1/L2 o SUPER impersonando).
 * DT/ARBITRO/VISOR son redirigidos a su home.
 */
function AdminOnlyRoute({ children }: { children: React.ReactNode }) {
  const user = useAuthStore((s) => s.user)
  const impersonation = useAuthStore((s) => s.impersonation)
  const isSuper = user?.role === 'SUPER_ADMIN'
  const isAdmin = user?.role === 'ADMIN_L1' || user?.role === 'ADMIN_L2'
  // Super admin sin impersonar tampoco accede al dashboard del tenant.
  if (isSuper && !impersonation) return <Navigate to="/organizations" replace />
  if (!isSuper && !isAdmin) return <Navigate to={homeForRole(user?.role)} replace />
  return <>{children}</>
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        path="/"
        element={
          <PrivateRoute>
            <Layout />
          </PrivateRoute>
        }
      >
        <Route index element={<AdminOnlyRoute><DashboardPage /></AdminOnlyRoute>} />
        <Route path="teams" element={<TenantRoute><TeamsPage /></TenantRoute>} />
        <Route path="teams/:id" element={<TenantRoute><TeamDetailPage /></TenantRoute>} />
        <Route path="players" element={<TenantRoute><PlayersPage /></TenantRoute>} />
        <Route path="tournaments" element={<TenantRoute><TournamentsPage /></TenantRoute>} />
        <Route path="matches" element={<TenantRoute><MatchesPage /></TenantRoute>} />
        {/* Carga de alineación (DT del equipo, árbitro asignado, o admin). */}
        <Route path="matches/:matchId/lineup/:teamId" element={<TenantRoute><MatchLineupPage /></TenantRoute>} />
        {/* Cédula arbitral (V6) — accesible al árbitro asignado y a admins. */}
        <Route path="matches/:matchId/cedula" element={<TenantRoute><RefereeSheetPage /></TenantRoute>} />
        <Route path="standings" element={<TenantRoute><StandingsPage /></TenantRoute>} />
        <Route path="users" element={<AdminOnlyRoute><UsersPage /></AdminOnlyRoute>} />
        <Route path="suspensions" element={<AdminOnlyRoute><SuspensionsPage /></AdminOnlyRoute>} />
        {/* /profile accesible para CUALQUIER usuario logueado: cambiar su propia contraseña. */}
        <Route path="profile" element={<ProfilePage />} />
        <Route path="organizations" element={<SuperAdminRoute><OrganizationsPage /></SuperAdminRoute>} />
      </Route>
    </Routes>
  )
}
