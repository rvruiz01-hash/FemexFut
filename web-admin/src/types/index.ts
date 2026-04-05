// ── Tenant ──
export interface Tenant {
  id: string
  name: string
  slug: string
  config: Record<string, unknown> | null
  isActive: boolean
  createdAt: string
  updatedAt: string
}

// ── User ──
export interface User {
  id: string
  tenantId: string | null
  email: string
  name: string
  role: 'ADMIN' | 'REFEREE' | 'DELEGATE' | 'VIEWER'
  avatarUrl: string | null
  isActive: boolean
  createdAt: string
}

// ── Team ──
export interface Team {
  id: string
  tenantId: string
  name: string
  shortName: string | null
  logoUrl: string | null
  colors: { primary: string; secondary: string } | null
  delegateId: string | null
  isActive: boolean
  createdAt: string
  updatedAt: string
}

// ── Player ──
export interface Player {
  id: string
  tenantId: string
  teamId: string
  name: string
  jerseyNumber: number | null
  position: 'GK' | 'DEF' | 'MID' | 'FWD'
  birthDate: string | null
  curp: string | null
  photoUrl: string | null
  isActive: boolean
  createdAt: string
  updatedAt: string
}

// ── Tournament ──
export interface Tournament {
  id: string
  tenantId: string
  name: string
  format: 'LEAGUE' | 'KNOCKOUT' | 'GROUP_STAGE'
  status: 'DRAFT' | 'ACTIVE' | 'FINISHED' | 'CANCELLED'
  maxTeams: number | null
  startDate: string | null
  endDate: string | null
  createdAt: string
  updatedAt: string
}

// ── Season ──
export interface Season {
  id: string
  tenantId: string
  tournamentId: string
  name: string
  startDate: string | null
  endDate: string | null
  isCurrent: boolean
  createdAt: string
}

// ── Venue ──
export interface Venue {
  id: string
  tenantId: string
  name: string
  address: string | null
  capacity: number | null
  latitude: number | null
  longitude: number | null
  createdAt: string
}

// ── Referee ──
export interface Referee {
  id: string
  tenantId: string
  userId: string | null
  name: string
  licenseNumber: string | null
  isActive: boolean
  createdAt: string
}

// ── Match ──
export interface Match {
  id: string
  tenantId: string
  tournamentId: string
  homeTeamId: string
  awayTeamId: string
  homeTeamName?: string
  awayTeamName?: string
  venueId: string | null
  refereeId: string | null
  matchDate: string
  status: 'SCHEDULED' | 'LIVE' | 'FINISHED' | 'POSTPONED' | 'CANCELLED'
  homeScore: number
  awayScore: number
  matchday: number | null
  round: string | null
  createdAt: string
  updatedAt: string
}

// ── MatchEvent ──
export interface MatchEvent {
  id: string
  matchId: string
  type: 'GOAL' | 'YELLOW_CARD' | 'RED_CARD' | 'SUBSTITUTION' | 'OWN_GOAL' | 'PENALTY'
  playerId: string | null
  playerName?: string
  teamId: string
  teamName?: string
  minute: number
  description: string | null
  createdAt: string
}

// ── Standing ──
export interface Standing {
  position: number
  teamId: string
  teamName: string
  played: number
  won: number
  drawn: number
  lost: number
  goalsFor: number
  goalsAgainst: number
  goalDifference: number
  points: number
}

// ── API Response wrappers ──
export interface ApiResponse<T> {
  data: T
  message?: string
}

export interface PaginatedResponse<T> {
  data: T[]
  total: number
  page: number
  pageSize: number
}

// ── Auth ──
export interface LoginRequest {
  email: string
  password: string
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  user: User
}

// ── Dashboard Stats ──
export interface DashboardStats {
  totalTeams: number
  totalPlayers: number
  totalTournaments: number
  totalMatches: number
  matchesPlayed: number
  matchesScheduled: number
  topScorers: Array<{ playerName: string; goals: number; teamName: string }>
}
