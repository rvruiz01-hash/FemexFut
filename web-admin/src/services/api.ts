import axios from 'axios'
import { useAuthStore } from '../store/authStore'

const api = axios.create({
  baseURL: '/api/v1',
  headers: { 'Content-Type': 'application/json' },
})

api.interceptors.request.use((config) => {
  const token = useAuthStore.getState().accessToken
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config
    if (error.response?.status === 401 && !originalRequest._retry) {
      originalRequest._retry = true
      const refreshToken = useAuthStore.getState().refreshToken
      if (refreshToken) {
        try {
          const res = await axios.post('/api/v1/auth/refresh', { refreshToken })
          const { accessToken, refreshToken: newRefresh, user } = res.data.data
          useAuthStore.getState().setAuth(accessToken, newRefresh, user)
          originalRequest.headers.Authorization = `Bearer ${accessToken}`
          return api(originalRequest)
        } catch {
          useAuthStore.getState().logout()
        }
      }
    }
    return Promise.reject(error)
  }
)

// Auth
export const authApi = {
  login: (email: string, password: string) => api.post('/auth/login', { email, password }),
  register: (data: { email: string; password: string; name: string; tenantId?: string }) => api.post('/auth/register', data),
}

// Teams
export const teamsApi = {
  getAll: () => api.get('/teams'),
  getById: (id: string) => api.get(`/teams/${id}`),
  create: (data: { name: string; shortName?: string; logoUrl?: string }) => api.post('/teams', data),
  update: (id: string, data: { name: string; shortName?: string; logoUrl?: string }) => api.put(`/teams/${id}`, data),
  delete: (id: string) => api.delete(`/teams/${id}`),
}

// Players
export const playersApi = {
  getAll: (teamId?: string) => api.get('/players', { params: { teamId } }),
  getByTeam: (teamId: string) => api.get(`/teams/${teamId}/players`),
  create: (data: { teamId: string; name: string; jerseyNumber?: number; position: string; curp?: string }) => api.post('/players', data),
  update: (id: string, data: { teamId: string; name: string; jerseyNumber?: number; position: string; curp?: string }) => api.put(`/players/${id}`, data),
  delete: (id: string) => api.delete(`/players/${id}`),
}

// Tournaments
export const tournamentsApi = {
  getAll: () => api.get('/tournaments'),
  getById: (id: string) => api.get(`/tournaments/${id}`),
  create: (data: { name: string; format?: string; startDate?: string; endDate?: string }) => api.post('/tournaments', data),
  update: (id: string, data: { name: string; format?: string }) => api.put(`/tournaments/${id}`, data),
  delete: (id: string) => api.delete(`/tournaments/${id}`),
  generateFixtures: (tournamentId: string, doubleRound: boolean = true) =>
    api.post(`/tournaments/${tournamentId}/generate-fixtures`, { tournamentId, doubleRound }),
  getStandings: (tournamentId: string) => api.get(`/tournaments/${tournamentId}/standings`),
}

// Matches
export const matchesApi = {
  getAll: (params?: { tournamentId?: string; matchday?: number }) => api.get('/matches', { params }),
  create: (data: { tournamentId: string; homeTeamId: string; awayTeamId: string; matchDate: string; matchday?: number }) => api.post('/matches', data),
  update: (id: string, data: { matchDate?: string; matchday?: number; status?: string; homeScore?: number; awayScore?: number }) => api.put(`/matches/${id}`, data),
  delete: (id: string) => api.delete(`/matches/${id}`),
  addEvent: (matchId: string, data: { type: string; playerId?: string; teamId: string; minute: number }) => api.post(`/matches/${matchId}/events`, data),
  getEvents: (matchId: string) => api.get(`/matches/${matchId}/events`),
}

// Dashboard
export const dashboardApi = {
  getStats: () => api.get('/dashboard/stats'),
}

export default api
