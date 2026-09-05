import { create } from 'zustand'

interface User {
  id: string
  email: string
  name: string
  role: string
  ownerL1Id: string | null
  avatarUrl: string | null
}

/**
 * Sólo relevante cuando el user logueado es SUPER_ADMIN.
 * Cuando hay valor, todas las requests inyectan el header X-Impersonate-L1
 * para que el backend resuelva el ownerL1Id efectivo a esta org.
 */
interface Impersonation {
  l1Id: string
  organizationName: string
}

interface AuthState {
  accessToken: string | null
  refreshToken: string | null
  user: User | null
  isAuthenticated: boolean
  impersonation: Impersonation | null
  setAuth: (accessToken: string, refreshToken: string, user: User) => void
  logout: () => void
  startImpersonation: (l1Id: string, organizationName: string) => void
  stopImpersonation: () => void
}

const loadImpersonation = (): Impersonation | null => {
  const raw = localStorage.getItem('impersonation')
  return raw ? JSON.parse(raw) : null
}

export const useAuthStore = create<AuthState>((set) => ({
  accessToken: localStorage.getItem('accessToken'),
  refreshToken: localStorage.getItem('refreshToken'),
  user: localStorage.getItem('user') ? JSON.parse(localStorage.getItem('user')!) : null,
  isAuthenticated: !!localStorage.getItem('accessToken'),
  impersonation: loadImpersonation(),

  setAuth: (accessToken, refreshToken, user) => {
    localStorage.setItem('accessToken', accessToken)
    localStorage.setItem('refreshToken', refreshToken)
    localStorage.setItem('user', JSON.stringify(user))
    set({ accessToken, refreshToken, user, isAuthenticated: true })
  },

  logout: () => {
    localStorage.removeItem('accessToken')
    localStorage.removeItem('refreshToken')
    localStorage.removeItem('user')
    localStorage.removeItem('impersonation')
    set({ accessToken: null, refreshToken: null, user: null, isAuthenticated: false, impersonation: null })
  },

  startImpersonation: (l1Id, organizationName) => {
    const imp = { l1Id, organizationName }
    localStorage.setItem('impersonation', JSON.stringify(imp))
    set({ impersonation: imp })
  },

  stopImpersonation: () => {
    localStorage.removeItem('impersonation')
    set({ impersonation: null })
  },
}))
