import axios from 'axios'
import { useAuthStore } from '../store/authStore'

const api = axios.create({
  baseURL: '/api/v1',
  headers: { 'Content-Type': 'application/json' },
})

api.interceptors.request.use((config) => {
  const state = useAuthStore.getState()
  if (state.accessToken) {
    config.headers.Authorization = `Bearer ${state.accessToken}`
  }
  // Impersonación: si el SUPER_ADMIN está "viendo como" un L1, inyectar el header.
  // El backend lo honra sólo si el JWT pertenece a SUPER_ADMIN, así que es seguro
  // mandarlo siempre que el store tenga valor.
  if (state.impersonation) {
    config.headers['X-Impersonate-L1'] = state.impersonation.l1Id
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
// tournamentId es OBLIGATORIO: un equipo pertenece a un único torneo.
// dtUserId es opcional: usuario con role=DT que administra el equipo. null/'' = "Sin DT".
export interface TeamPayload {
  tournamentId: string
  name: string
  shortName?: string
  logoUrl?: string
  dtUserId?: string | null
}

export const teamsApi = {
  getAll: () => api.get('/teams'),
  getById: (id: string) => api.get(`/teams/${id}`),
  create: (data: TeamPayload) => api.post('/teams', data),
  update: (id: string, data: TeamPayload) => api.put(`/teams/${id}`, data),
  delete: (id: string) => api.delete(`/teams/${id}`),
  replicate: (id: string, targetTournamentId: string) =>
    api.post(`/teams/${id}/replicate`, { targetTournamentId }),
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
export interface TournamentMutationPayload {
  name: string
  format?: string
  startDate?: string
  endDate?: string
  startersPerTeam?: number | null
  substitutions?: string
  periodMinutes?: number
  substitutesCount?: number | null
  requiresBackupGoalkeeper?: boolean
  minStaffCount?: number
}

export const tournamentsApi = {
  getAll: () => api.get('/tournaments'),
  getById: (id: string) => api.get(`/tournaments/${id}`),
  create: (data: TournamentMutationPayload) => api.post('/tournaments', data),
  update: (id: string, data: TournamentMutationPayload) => api.put(`/tournaments/${id}`, data),
  delete: (id: string) => api.delete(`/tournaments/${id}`),
  generateFixtures: (
    tournamentId: string,
    opts: {
      doubleRound?: boolean
      startersPerTeam?: number | null
      substitutions?: string
      periodMinutes?: number
      substitutesCount?: number | null
      requiresBackupGoalkeeper?: boolean
      minStaffCount?: number
    } = {}
  ) =>
    api.post(`/tournaments/${tournamentId}/generate-fixtures`, {
      tournamentId,
      doubleRound: opts.doubleRound ?? true,
      startersPerTeam: opts.startersPerTeam,
      substitutions: opts.substitutions,
      periodMinutes: opts.periodMinutes,
      substitutesCount: opts.substitutesCount,
      requiresBackupGoalkeeper: opts.requiresBackupGoalkeeper,
      minStaffCount: opts.minStaffCount,
    }),
  getStandings: (tournamentId: string) => api.get(`/tournaments/${tournamentId}/standings`),
}

// Matches
export interface MatchCreatePayload {
  tournamentId: string
  homeTeamId: string
  awayTeamId: string
  matchDate: string
  matchday: number
  startersPerTeam?: number | null
  substitutions?: string
  periodMinutes?: number
  substitutesCount?: number | null
  requiresBackupGoalkeeper?: boolean
  minStaffCount?: number
}

export interface MatchUpdatePayload {
  matchDate?: string
  matchday?: number
  status?: string
  homeScore?: number
  awayScore?: number
  startersPerTeam?: number | null
  substitutions?: string
  periodMinutes?: number
  substitutesCount?: number | null
  requiresBackupGoalkeeper?: boolean
  minStaffCount?: number
}

export const matchesApi = {
  getAll: (params?: { tournamentId?: string; matchday?: number }) => api.get('/matches', { params }),
  getById: (id: string) => api.get(`/matches/${id}`),
  create: (data: MatchCreatePayload) => api.post('/matches', data),
  update: (id: string, data: MatchUpdatePayload) => api.put(`/matches/${id}`, data),
  delete: (id: string) => api.delete(`/matches/${id}`),
  addEvent: (matchId: string, data: { type: string; playerId?: string; teamId: string; minute: number }) => api.post(`/matches/${matchId}/events`, data),
  getEvents: (matchId: string) => api.get(`/matches/${matchId}/events`),
}

// Team Staff (cuerpo técnico) — vivido bajo cada team
export type TeamStaffRole =
  | 'DIRECTOR_TECNICO' | 'AUXILIAR_TECNICO' | 'PREPARADOR_FISICO'
  | 'ENTRENADOR_PORTEROS' | 'MEDICO' | 'FISIOTERAPEUTA' | 'DELEGADO' | 'UTILERO'

export const TEAM_STAFF_ROLE_LABELS: Record<TeamStaffRole, string> = {
  DIRECTOR_TECNICO: 'Director Técnico',
  AUXILIAR_TECNICO: 'Auxiliar Técnico',
  PREPARADOR_FISICO: 'Preparador Físico',
  ENTRENADOR_PORTEROS: 'Entrenador de Porteros',
  MEDICO: 'Médico',
  FISIOTERAPEUTA: 'Fisioterapeuta',
  DELEGADO: 'Delegado',
  UTILERO: 'Utilero',
}

export const TEAM_STAFF_ROLE_COLORS: Record<TeamStaffRole, string> = {
  DIRECTOR_TECNICO: 'bg-purple-100 text-purple-800',
  AUXILIAR_TECNICO: 'bg-indigo-100 text-indigo-800',
  PREPARADOR_FISICO: 'bg-cyan-100 text-cyan-800',
  ENTRENADOR_PORTEROS: 'bg-yellow-100 text-yellow-800',
  MEDICO: 'bg-red-100 text-red-800',
  FISIOTERAPEUTA: 'bg-pink-100 text-pink-800',
  DELEGADO: 'bg-blue-100 text-blue-800',
  UTILERO: 'bg-gray-100 text-gray-800',
}

export interface TeamStaffPayload { name: string; role: TeamStaffRole; photoUrl?: string }

export interface TeamStaffMember {
  id: string
  ownerL1Id: string
  teamId: string
  name: string
  role: TeamStaffRole
  photoUrl?: string | null
  isActive: boolean
  syncVersion: number
}

export const teamStaffApi = {
  getByTeam: (teamId: string) => api.get(`/teams/${teamId}/staff`),
  create: (teamId: string, data: TeamStaffPayload) => api.post(`/teams/${teamId}/staff`, data),
  update: (teamId: string, id: string, data: TeamStaffPayload) => api.put(`/teams/${teamId}/staff/${id}`, data),
  delete: (teamId: string, id: string) => api.delete(`/teams/${teamId}/staff/${id}`),
}

// Match Lineups
export type LineupPlayerRole = 'STARTER' | 'SUBSTITUTE'
export type LineupStatus = 'DRAFT' | 'CONFIRMED'

export interface LineupPlayerEntry {
  playerId: string
  role: LineupPlayerRole
  isBackupGoalkeeper: boolean
}
export interface LineupStaffEntry { teamStaffId: string }
export interface LineupPayload {
  status: LineupStatus
  captainPlayerId?: string | null
  goalkeeperPlayerId?: string | null
  players: LineupPlayerEntry[]
  staff: LineupStaffEntry[]
}

export interface MatchLineupResponse {
  id: string
  matchId: string
  teamId: string
  status: LineupStatus
  captainPlayerId?: string | null
  goalkeeperPlayerId?: string | null
  players: LineupPlayerEntry[]
  staff: LineupStaffEntry[]
  submittedBy?: string | null
  submittedAt?: string | null
  lastModifiedBy?: string | null
  lastModifiedAt?: string | null
  syncVersion: number
}

export const matchLineupsApi = {
  list: (matchId: string) => api.get(`/matches/${matchId}/lineups`),
  getByTeam: (matchId: string, teamId: string) => api.get(`/matches/${matchId}/lineups/${teamId}`),
  save: (matchId: string, teamId: string, data: LineupPayload) => api.put(`/matches/${matchId}/lineups/${teamId}`, data),
}

// Referee Sheets (cédula arbitral — V6 / Fase D-1)
export type RefereeSheetStatus = 'PENDING' | 'IN_REVIEW' | 'CLOSED' | 'DEFAULT'
export type RefereeEventType =
  | 'GOAL' | 'YELLOW_CARD' | 'RED_CARD' | 'SECOND_YELLOW'
  | 'SUBSTITUTION' | 'INJURY'
  | 'OWN_GOAL' | 'PENALTY_SCORED' | 'PENALTY_MISSED'
export type GoalType = 'NORMAL' | 'PENALTY' | 'OWN_GOAL'

export interface RefereeEventPayload {
  type: RefereeEventType
  teamId: string
  playerId?: string | null
  minute: number
  half?: number | null              // 1=1T 2=2T 3=ET1 4=ET2
  extraPlayerId?: string | null     // SUBSTITUTION: jugador que entra
  reason?: string | null
  goalType?: GoalType | null
  extraData?: string
}

export interface RefereeEventResponse {
  id: string
  matchId: string
  type: RefereeEventType
  teamId: string
  playerId: string | null
  minute: number
  half: number | null
  extraPlayerId: string | null
  reason: string | null
  goalType: GoalType | null
  extraData: string
  createdBy: string | null
  createdAt: string
}

export interface RefereeSheetResponse {
  id: string
  matchId: string
  status: RefereeSheetStatus
  defaultReason: string | null
  summaryNotes: string | null
  pdfUrl: string | null
  signatureReferee: string | null
  signatureHomeCaptain: string | null
  signatureAwayCaptain: string | null
  captainHomePlayerId: string | null
  captainAwayPlayerId: string | null
  closedBy: string | null
  closedAt: string | null
  adminModifiedBy: string | null
  adminModifiedAt: string | null
  lastModifiedBy: string | null
  lastModifiedAt: string | null
  events: RefereeEventResponse[]
  syncVersion: number
}

export const refereeSheetsApi = {
  getByMatch: (matchId: string) => api.get(`/matches/${matchId}/referee-sheet`),
  update: (matchId: string, data: { summaryNotes?: string | null; captainHomePlayerId?: string | null; captainAwayPlayerId?: string | null }) =>
    api.put(`/matches/${matchId}/referee-sheet`, data),
  close: (matchId: string, data: {
    summaryNotes?: string | null
    captainHomePlayerId?: string | null
    captainAwayPlayerId?: string | null
    signatureReferee?: string | null
    signatureHomeCaptain?: string | null
    signatureAwayCaptain?: string | null
  }) =>
    api.post(`/matches/${matchId}/referee-sheet/close`, data),
  saveSignatures: (matchId: string, data: {
    signatureReferee?: string | null
    signatureHomeCaptain?: string | null
    signatureAwayCaptain?: string | null
  }) =>
    api.post(`/matches/${matchId}/referee-sheet/signatures`, data),
  markDefault: (matchId: string, defaultReason: string) =>
    api.post(`/matches/${matchId}/referee-sheet/default`, { defaultReason }),
  reopen: (matchId: string) =>
    api.post(`/matches/${matchId}/referee-sheet/reopen`, {}),
  addEvent: (matchId: string, data: RefereeEventPayload) =>
    api.post(`/matches/${matchId}/referee-sheet/events`, data),
  updateEvent: (matchId: string, eventId: string, data: RefereeEventPayload) =>
    api.put(`/matches/${matchId}/referee-sheet/events/${eventId}`, data),
  deleteEvent: (matchId: string, eventId: string) =>
    api.delete(`/matches/${matchId}/referee-sheet/events/${eventId}`),
  // D-4: descargar PDF generado (sólo disponible si la cédula está CLOSED/DEFAULT y pdfUrl != null)
  downloadPdf: (matchId: string) =>
    api.get(`/matches/${matchId}/referee-sheet/pdf`, { responseType: 'blob' }),
}

// Match Referees (asignación de árbitros a partidos)
export type RefereeRole = 'CENTRAL' | 'ASSISTANT_1' | 'ASSISTANT_2'

export interface MatchRefereePayload {
  role: RefereeRole
  userId?: string | null
  name?: string | null
  licenseNumber?: string | null
}

export const matchRefereesApi = {
  list: (matchId: string) => api.get(`/matches/${matchId}/referees`),
  setAll: (matchId: string, referees: MatchRefereePayload[]) =>
    api.put(`/matches/${matchId}/referees`, { referees }),
}

// Dashboard
export const dashboardApi = {
  getStats: () => api.get('/dashboard/stats'),
  getOverview: () => api.get('/dashboard/overview'),
}

// Organizations (ADMIN_L1 management — solo SUPER_ADMIN)
export interface OrganizationPayload {
  adminName: string
  email: string
  password: string
  organizationName: string
  organizationSlug: string
  organizationLogoUrl?: string | null
  acceptAutoSlug?: boolean
}

export const organizationsApi = {
  getAll: () => api.get('/admin/organizations'),
  checkSlug: (slug: string) => api.get('/admin/organizations/check-slug', { params: { slug } }),
  create: (data: OrganizationPayload) => api.post('/admin/organizations', data),
  toggleActive: (id: string) => api.put(`/admin/organizations/${id}/toggle-active`),
  delete: (id: string) => api.delete(`/admin/organizations/${id}`),
}

// Users (gestión interna del tenant — L1/L2)
export type UserRoleManaged = 'ADMIN_L2' | 'DT' | 'ARBITRO' | 'VISOR'

export interface CreateUserPayload {
  name: string
  email: string
  password: string
  role: UserRoleManaged
  licenseNumber?: string
  tournamentIds?: string[]
}

export interface UpdateUserPayload {
  name: string
  email: string
  password?: string
  licenseNumber?: string
}

export const usersApi = {
  getAll: () => api.get('/admin/users'),
  create: (data: CreateUserPayload) => api.post('/admin/users', data),
  update: (id: string, data: UpdateUserPayload) => api.put(`/admin/users/${id}`, data),
  toggleActive: (id: string) => api.put(`/admin/users/${id}/toggle-active`),
  delete: (id: string) => api.delete(`/admin/users/${id}`),
  assignVisorTournaments: (id: string, tournamentIds: string[]) =>
    api.put(`/admin/users/${id}/visor-tournaments`, { tournamentIds }),
}

// Player Suspensions (Cédula arbitral — V7 / Fase D-3)
export type DeactivationReason = 'EXPIRED' | 'MATCHES_COMPLETED' | 'CANCELLED'

export interface PlayerSuspensionPayload {
  playerId: string
  reason: string
  startsAt: string         // ISO date
  endsAt?: string | null
  matchesCount?: number | null
}

export interface PlayerSuspensionUpdatePayload {
  reason: string
  startsAt: string
  endsAt?: string | null
  matchesCount?: number | null
  matchesRemaining?: number | null
}

export interface PlayerSuspensionDto {
  id: string
  playerId: string
  playerName: string
  teamId: string
  teamName: string
  reason: string
  startsAt: string
  endsAt?: string | null
  matchesCount?: number | null
  matchesRemaining?: number | null
  isActive: boolean
  deactivatedAt?: string | null
  deactivationReason?: DeactivationReason | null
  createdAt: string
  createdBy?: string | null
  syncVersion: number
}

export const suspensionsApi = {
  list: (params?: { activeOnly?: boolean; playerId?: string; teamId?: string }) =>
    api.get('/admin/suspensions', { params }),
  getById: (id: string) => api.get(`/admin/suspensions/${id}`),
  create: (data: PlayerSuspensionPayload) => api.post('/admin/suspensions', data),
  update: (id: string, data: PlayerSuspensionUpdatePayload) => api.put(`/admin/suspensions/${id}`, data),
  cancel: (id: string) => api.delete(`/admin/suspensions/${id}`),
  getForPlayer: (playerId: string) => api.get(`/players/${playerId}/suspensions`),
}

export const meApi = {
  changePassword: (currentPassword: string, newPassword: string) =>
    api.put('/me/password', { currentPassword, newPassword }),
}

export default api
