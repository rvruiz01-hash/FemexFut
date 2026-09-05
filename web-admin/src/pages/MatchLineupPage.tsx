import { useEffect, useMemo, useState } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  matchesApi, teamsApi, playersApi, teamStaffApi, matchLineupsApi, suspensionsApi,
  TEAM_STAFF_ROLE_LABELS, TEAM_STAFF_ROLE_COLORS,
  type LineupPayload, type LineupStatus, type LineupPlayerEntry, type LineupStaffEntry,
  type MatchLineupResponse, type TeamStaffMember, type PlayerSuspensionDto,
} from '../services/api'
import { ArrowLeft, Save, CheckCircle2, AlertCircle, Shield } from 'lucide-react'

interface Player {
  id: string
  name: string
  jerseyNumber: number | null
  position: 'GK' | 'DEF' | 'MID' | 'FWD'
}

interface MatchDetail {
  id: string
  homeTeamId: string
  awayTeamId: string
  homeTeamName: string | null
  awayTeamName: string | null
  matchDate: string
  matchday: number | null
  startersPerTeam: number | null
  substitutesCount: number | null
  requiresBackupGoalkeeper: boolean
  minStaffCount: number
  status: string
}

interface TeamLite {
  id: string
  name: string
  shortName: string | null
}

const positionLabel: Record<string, string> = {
  GK: 'Portero', DEF: 'Defensa', MID: 'Mediocampista', FWD: 'Delantero',
}

export default function MatchLineupPage() {
  const { matchId, teamId } = useParams<{ matchId: string; teamId: string }>()
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  const { data: matchData, isLoading: matchLoading } = useQuery({
    queryKey: ['match', matchId],
    queryFn: () => matchesApi.getById(matchId!),
    enabled: !!matchId,
  })

  const { data: teamData, isLoading: teamLoading } = useQuery({
    queryKey: ['team', teamId],
    queryFn: () => teamsApi.getById(teamId!),
    enabled: !!teamId,
  })

  const { data: playersData, isLoading: playersLoading } = useQuery({
    queryKey: ['teamPlayers', teamId],
    queryFn: () => playersApi.getByTeam(teamId!),
    enabled: !!teamId,
  })

  const { data: staffData, isLoading: staffLoading } = useQuery({
    queryKey: ['teamStaff', teamId],
    queryFn: () => teamStaffApi.getByTeam(teamId!),
    enabled: !!teamId,
  })

  const { data: lineupData, isLoading: lineupLoading } = useQuery({
    queryKey: ['matchLineup', matchId, teamId],
    queryFn: () => matchLineupsApi.getByTeam(matchId!, teamId!),
    enabled: !!matchId && !!teamId,
  })

  // D-3: suspensiones activas del equipo, para deshabilitar a los jugadores afectados.
  const { data: suspensionsData } = useQuery({
    queryKey: ['suspensions', { activeOnly: true, teamId }],
    queryFn: () => suspensionsApi.list({ activeOnly: true, teamId: teamId! }),
    enabled: !!teamId,
  })
  const teamSuspensions: PlayerSuspensionDto[] = suspensionsData?.data?.data ?? []
  const suspendedById = useMemo(() => {
    const m: Record<string, PlayerSuspensionDto> = {}
    for (const s of teamSuspensions) m[s.playerId] = s
    return m
  }, [teamSuspensions])

  const match: MatchDetail | null = matchData?.data?.data ?? null
  const team: TeamLite | null = teamData?.data?.data ?? null
  const players: Player[] = playersData?.data?.data ?? []
  const staff: TeamStaffMember[] = staffData?.data?.data ?? []
  const existingLineup: MatchLineupResponse | null = lineupData?.data?.data ?? null

  // Local form state
  const [starterIds, setStarterIds] = useState<Set<string>>(new Set())
  const [substituteIds, setSubstituteIds] = useState<Set<string>>(new Set())
  const [backupGkIds, setBackupGkIds] = useState<Set<string>>(new Set())
  const [staffIds, setStaffIds] = useState<Set<string>>(new Set())
  const [captainId, setCaptainId] = useState<string | null>(null)
  const [designatedGkId, setDesignatedGkId] = useState<string | null>(null)
  const [status, setStatus] = useState<LineupStatus>('DRAFT')
  const [hydrated, setHydrated] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)
  const [validationErrors, setValidationErrors] = useState<string[]>([])

  // Hydrate from existing lineup
  useEffect(() => {
    if (existingLineup && !hydrated) {
      const starters = new Set<string>()
      const subs = new Set<string>()
      const backups = new Set<string>()
      for (const p of existingLineup.players) {
        if (p.role === 'STARTER') starters.add(p.playerId)
        else subs.add(p.playerId)
        if (p.isBackupGoalkeeper) backups.add(p.playerId)
      }
      setStarterIds(starters)
      setSubstituteIds(subs)
      setBackupGkIds(backups)
      setStaffIds(new Set(existingLineup.staff.map(s => s.teamStaffId)))
      setCaptainId(existingLineup.captainPlayerId ?? null)
      setDesignatedGkId(existingLineup.goalkeeperPlayerId ?? null)
      setStatus(existingLineup.status)
      setHydrated(true)
    }
  }, [existingLineup, hydrated])

  const playersById = useMemo(() => Object.fromEntries(players.map(p => [p.id, p])), [players])

  // Goalkeeper detection: hay GK natural entre titulares?
  const naturalGkInStarters = useMemo(() => {
    return players.find(p => starterIds.has(p.id) && p.position === 'GK') ?? null
  }, [players, starterIds])

  // Auto-clear designatedGkId si hay GK natural
  useEffect(() => {
    if (naturalGkInStarters && designatedGkId) setDesignatedGkId(null)
  }, [naturalGkInStarters, designatedGkId])

  // Auto-remover capitán/designated/backup si ese player ya no está en su sección
  useEffect(() => {
    if (captainId && !starterIds.has(captainId)) setCaptainId(null)
  }, [captainId, starterIds])
  useEffect(() => {
    if (designatedGkId && !starterIds.has(designatedGkId)) setDesignatedGkId(null)
  }, [designatedGkId, starterIds])
  useEffect(() => {
    setBackupGkIds(prev => {
      const next = new Set<string>()
      for (const pid of prev) if (substituteIds.has(pid)) next.add(pid)
      return next
    })
  }, [substituteIds])

  const togglePlayer = (pid: string, section: 'starters' | 'substitutes') => {
    if (section === 'starters') {
      setStarterIds(prev => {
        const next = new Set(prev)
        if (next.has(pid)) {
          next.delete(pid)
        } else {
          next.add(pid)
          // Remove from substitutes if was there
          setSubstituteIds(s => { const ns = new Set(s); ns.delete(pid); return ns })
        }
        return next
      })
    } else {
      setSubstituteIds(prev => {
        const next = new Set(prev)
        if (next.has(pid)) {
          next.delete(pid)
        } else {
          next.add(pid)
          setStarterIds(s => { const ns = new Set(s); ns.delete(pid); return ns })
        }
        return next
      })
    }
  }

  const toggleStaff = (sid: string) => {
    setStaffIds(prev => {
      const next = new Set(prev)
      if (next.has(sid)) next.delete(sid)
      else next.add(sid)
      return next
    })
  }

  const toggleBackupGk = (pid: string) => {
    setBackupGkIds(prev => {
      const next = new Set<string>()
      // Solo uno marcable
      if (!prev.has(pid)) next.add(pid)
      return next
    })
  }

  const isLoading = matchLoading || teamLoading || playersLoading || staffLoading || lineupLoading

  const buildPayload = (st: LineupStatus): LineupPayload => {
    const playerEntries: LineupPlayerEntry[] = []
    for (const pid of starterIds) {
      playerEntries.push({ playerId: pid, role: 'STARTER', isBackupGoalkeeper: false })
    }
    for (const pid of substituteIds) {
      playerEntries.push({
        playerId: pid, role: 'SUBSTITUTE',
        isBackupGoalkeeper: backupGkIds.has(pid),
      })
    }
    const staffEntries: LineupStaffEntry[] = Array.from(staffIds).map(id => ({ teamStaffId: id }))
    return {
      status: st,
      captainPlayerId: captainId,
      goalkeeperPlayerId: naturalGkInStarters ? null : designatedGkId,
      players: playerEntries,
      staff: staffEntries,
    }
  }

  const validateForConfirm = (): string[] => {
    if (!match) return ['No se cargó el partido']
    const errs: string[] = []
    // starters count
    if (match.startersPerTeam !== null && starterIds.size !== match.startersPerTeam) {
      errs.push(`Se requieren ${match.startersPerTeam} titulares (hay ${starterIds.size}).`)
    }
    if (match.substitutesCount !== null && substituteIds.size !== match.substitutesCount) {
      errs.push(`Se requieren ${match.substitutesCount} suplentes (hay ${substituteIds.size}).`)
    }
    if (!captainId) errs.push('Tenés que designar un capitán.')
    // Portero
    if (!naturalGkInStarters && !designatedGkId) {
      errs.push('Tenés que designar un portero entre los titulares.')
    }
    // Backup GK
    if (match.requiresBackupGoalkeeper) {
      const hasBackup = Array.from(substituteIds).some(pid => {
        if (backupGkIds.has(pid)) return true
        const p = playersById[pid]
        return p?.position === 'GK'
      })
      if (!hasBackup) errs.push('Se requiere al menos un portero suplente.')
    }
    if (staffIds.size < match.minStaffCount) {
      errs.push(`Mínimo ${match.minStaffCount} miembros del cuerpo técnico (hay ${staffIds.size}).`)
    }
    return errs
  }

  const saveMutation = useMutation({
    mutationFn: (st: LineupStatus) => matchLineupsApi.save(matchId!, teamId!, buildPayload(st)),
    onSuccess: (_, st) => {
      setServerError(null)
      setValidationErrors([])
      queryClient.invalidateQueries({ queryKey: ['matchLineup', matchId, teamId] })
      setStatus(st)
    },
    onError: (err: { response?: { data?: { error?: string; message?: string } } }) => {
      setServerError(err.response?.data?.error || err.response?.data?.message || 'Error al guardar')
    },
  })

  const handleSaveDraft = () => {
    setValidationErrors([])
    saveMutation.mutate('DRAFT')
  }
  const handleConfirm = () => {
    const errs = validateForConfirm()
    if (errs.length > 0) {
      setValidationErrors(errs)
      return
    }
    saveMutation.mutate('CONFIRMED')
  }

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-20">
        <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-primary-600" />
      </div>
    )
  }

  if (!match || !team) {
    return (
      <div className="text-center py-20">
        <p className="text-gray-500">No se encontró el partido o el equipo</p>
        <Link to="/matches" className="text-primary-600 hover:underline mt-2 inline-block">
          Volver a Partidos
        </Link>
      </div>
    )
  }

  const opponentName = team.id === match.homeTeamId
    ? (match.awayTeamName ?? 'Visitante')
    : (match.homeTeamName ?? 'Local')

  const requiredStartersLabel = match.startersPerTeam !== null ? String(match.startersPerTeam) : '—'
  const requiredSubsLabel = match.substitutesCount !== null ? String(match.substitutesCount) : '—'

  return (
    <div className="max-w-5xl mx-auto">
      <button
        onClick={() => navigate(-1)}
        className="inline-flex items-center gap-1 text-sm text-gray-500 hover:text-gray-700 mb-4"
      >
        <ArrowLeft size={16} />
        Volver
      </button>

      {/* Header */}
      <div className="bg-white rounded-xl shadow-sm p-6 mb-4">
        <div className="flex items-start justify-between flex-wrap gap-3">
          <div className="flex items-center gap-3">
            <div className="w-12 h-12 rounded-full bg-primary-600 flex items-center justify-center">
              <Shield size={24} className="text-white" />
            </div>
            <div>
              <h1 className="text-xl font-bold text-gray-900">{team.name}</h1>
              <p className="text-sm text-gray-500">vs {opponentName}</p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            {status === 'CONFIRMED' ? (
              <span className="inline-flex items-center gap-1 px-3 py-1 text-xs font-medium rounded-full bg-green-100 text-green-800">
                <CheckCircle2 size={12} /> Confirmada
              </span>
            ) : (
              <span className="inline-flex items-center gap-1 px-3 py-1 text-xs font-medium rounded-full bg-gray-100 text-gray-700">
                Borrador
              </span>
            )}
          </div>
        </div>

        <div className="mt-4 grid grid-cols-2 md:grid-cols-4 gap-3 text-xs">
          <div className="bg-gray-50 p-2 rounded">
            <p className="text-gray-500">Fecha</p>
            <p className="font-medium text-gray-800">
              {new Date(match.matchDate).toLocaleDateString('es-MX', {
                day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit',
              })}
            </p>
          </div>
          <div className="bg-gray-50 p-2 rounded">
            <p className="text-gray-500">Jornada</p>
            <p className="font-medium text-gray-800">{match.matchday ?? '—'}</p>
          </div>
          <div className="bg-gray-50 p-2 rounded">
            <p className="text-gray-500">Titulares / Suplentes</p>
            <p className="font-medium text-gray-800">{requiredStartersLabel} / {requiredSubsLabel}</p>
          </div>
          <div className="bg-gray-50 p-2 rounded">
            <p className="text-gray-500">Mín. cuerpo técnico</p>
            <p className="font-medium text-gray-800">
              {match.minStaffCount}
              {match.requiresBackupGoalkeeper && <span className="ml-1 text-amber-600">· GK suplente</span>}
            </p>
          </div>
        </div>

        {existingLineup?.lastModifiedAt && (
          <p className="text-xs text-gray-400 mt-3">
            Última modificación: {new Date(existingLineup.lastModifiedAt).toLocaleString('es-MX')}
          </p>
        )}
      </div>

      {/* Errors */}
      {validationErrors.length > 0 && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl p-4 mb-4">
          <div className="flex items-start gap-2">
            <AlertCircle size={18} className="text-amber-600 flex-shrink-0 mt-0.5" />
            <div className="text-sm text-amber-800">
              <p className="font-medium mb-1">No se puede confirmar la alineación:</p>
              <ul className="list-disc list-inside space-y-0.5">
                {validationErrors.map((e, i) => <li key={i}>{e}</li>)}
              </ul>
            </div>
          </div>
        </div>
      )}
      {serverError && (
        <div className="bg-red-50 border border-red-200 rounded-xl p-4 mb-4 text-sm text-red-700">
          {serverError}
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        {/* TITULARES */}
        <div className="bg-white rounded-xl shadow-sm p-4">
          <h2 className="font-semibold text-gray-800 mb-3 flex items-center justify-between">
            <span>Titulares</span>
            <span className="text-sm text-gray-500">{starterIds.size} / {requiredStartersLabel}</span>
          </h2>
          {players.length === 0 ? (
            <p className="text-sm text-gray-400 text-center py-6">El equipo no tiene jugadores</p>
          ) : (
            <div className="space-y-1 max-h-[500px] overflow-y-auto">
              {players.map(p => {
                const checked = starterIds.has(p.id)
                const subChecked = substituteIds.has(p.id)
                const isCaptain = captainId === p.id
                const isDesignatedGk = designatedGkId === p.id
                const isNaturalGk = p.position === 'GK'
                const susp = suspendedById[p.id]
                const tooltip = susp
                  ? susp.endsAt
                    ? `Suspendido hasta ${susp.endsAt.slice(0,10)} — ${susp.reason}`
                    : `Le quedan ${susp.matchesRemaining ?? 0} partidos — ${susp.reason}`
                  : undefined
                return (
                  <div key={p.id} className={`p-2 rounded-lg border ${checked ? 'border-primary-200 bg-primary-50' : 'border-transparent'} ${susp ? 'opacity-60' : ''}`} title={tooltip}>
                    <label className={`flex items-center gap-2 ${susp ? 'cursor-not-allowed' : 'cursor-pointer'}`}>
                      <input type="checkbox" checked={checked} disabled={subChecked || !!susp}
                        onChange={() => togglePlayer(p.id, 'starters')}
                        className="w-4 h-4 text-primary-600 rounded focus:ring-primary-500" />
                      <span className="w-6 text-xs text-center text-gray-500">{p.jerseyNumber ?? '-'}</span>
                      <span className="flex-1 text-sm text-gray-800 truncate">{p.name}</span>
                      {susp && <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-red-100 text-red-700 font-medium">Suspendido</span>}
                      <span className="text-xs text-gray-400">{positionLabel[p.position]}</span>
                    </label>
                    {checked && (
                      <div className="mt-1 ml-6 flex flex-wrap gap-3 text-xs">
                        <label className="inline-flex items-center gap-1 cursor-pointer">
                          <input type="radio" name="captain" checked={isCaptain}
                            onChange={() => setCaptainId(p.id)}
                            className="w-3 h-3 text-primary-600" />
                          <span>⚽ Capitán</span>
                        </label>
                        {!naturalGkInStarters && !isNaturalGk && (
                          <label className="inline-flex items-center gap-1 cursor-pointer">
                            <input type="radio" name="designatedGk" checked={isDesignatedGk}
                              onChange={() => setDesignatedGkId(p.id)}
                              className="w-3 h-3 text-yellow-600" />
                            <span>🧤 Portero designado</span>
                          </label>
                        )}
                        {isNaturalGk && (
                          <span className="inline-flex items-center gap-1 text-yellow-700">
                            🧤 Portero (natural)
                          </span>
                        )}
                      </div>
                    )}
                  </div>
                )
              })}
            </div>
          )}
        </div>

        {/* SUPLENTES */}
        <div className="bg-white rounded-xl shadow-sm p-4">
          <h2 className="font-semibold text-gray-800 mb-3 flex items-center justify-between">
            <span>Suplentes</span>
            <span className="text-sm text-gray-500">{substituteIds.size} / {requiredSubsLabel}</span>
          </h2>
          {players.length === 0 ? (
            <p className="text-sm text-gray-400 text-center py-6">El equipo no tiene jugadores</p>
          ) : (
            <div className="space-y-1 max-h-[500px] overflow-y-auto">
              {players.map(p => {
                const checked = substituteIds.has(p.id)
                const starterChecked = starterIds.has(p.id)
                const isNaturalGk = p.position === 'GK'
                const isBackup = backupGkIds.has(p.id)
                const susp = suspendedById[p.id]
                const tooltip = susp
                  ? susp.endsAt
                    ? `Suspendido hasta ${susp.endsAt.slice(0,10)} — ${susp.reason}`
                    : `Le quedan ${susp.matchesRemaining ?? 0} partidos — ${susp.reason}`
                  : undefined
                return (
                  <div key={p.id} className={`p-2 rounded-lg border ${checked ? 'border-blue-200 bg-blue-50' : 'border-transparent'} ${susp ? 'opacity-60' : ''}`} title={tooltip}>
                    <label className={`flex items-center gap-2 ${susp ? 'cursor-not-allowed' : 'cursor-pointer'}`}>
                      <input type="checkbox" checked={checked} disabled={starterChecked || !!susp}
                        onChange={() => togglePlayer(p.id, 'substitutes')}
                        className="w-4 h-4 text-blue-600 rounded focus:ring-blue-500" />
                      <span className="w-6 text-xs text-center text-gray-500">{p.jerseyNumber ?? '-'}</span>
                      <span className="flex-1 text-sm text-gray-800 truncate">{p.name}</span>
                      {susp && <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-red-100 text-red-700 font-medium">Suspendido</span>}
                      <span className="text-xs text-gray-400">{positionLabel[p.position]}</span>
                    </label>
                    {checked && match.requiresBackupGoalkeeper && !isNaturalGk && (
                      <div className="mt-1 ml-6 text-xs">
                        <label className="inline-flex items-center gap-1 cursor-pointer">
                          <input type="checkbox" checked={isBackup}
                            onChange={() => toggleBackupGk(p.id)}
                            className="w-3 h-3 text-yellow-600 rounded" />
                          <span>🧤 Portero suplente</span>
                        </label>
                      </div>
                    )}
                    {checked && isNaturalGk && (
                      <div className="mt-1 ml-6 text-xs text-yellow-700">🧤 Portero (natural)</div>
                    )}
                  </div>
                )
              })}
            </div>
          )}
        </div>

        {/* CUERPO TÉCNICO */}
        <div className="bg-white rounded-xl shadow-sm p-4">
          <h2 className="font-semibold text-gray-800 mb-3 flex items-center justify-between">
            <span>Cuerpo Técnico</span>
            <span className="text-sm text-gray-500">{staffIds.size} / mín. {match.minStaffCount}</span>
          </h2>
          {staff.length === 0 ? (
            <p className="text-sm text-gray-400 text-center py-6">
              El equipo no tiene cuerpo técnico cargado.{' '}
              <Link to={`/teams/${teamId}`} className="text-primary-600 hover:underline">Ir al equipo</Link>
            </p>
          ) : (
            <div className="space-y-1 max-h-[500px] overflow-y-auto">
              {staff.map(s => {
                const checked = staffIds.has(s.id)
                return (
                  <label key={s.id} className={`flex items-center gap-2 p-2 rounded-lg border cursor-pointer ${checked ? 'border-purple-200 bg-purple-50' : 'border-transparent'}`}>
                    <input type="checkbox" checked={checked}
                      onChange={() => toggleStaff(s.id)}
                      className="w-4 h-4 text-purple-600 rounded focus:ring-purple-500" />
                    <span className="flex-1 text-sm text-gray-800 truncate">{s.name}</span>
                    <span className={`inline-flex px-2 py-0.5 text-xs font-medium rounded-full ${TEAM_STAFF_ROLE_COLORS[s.role]}`}>
                      {TEAM_STAFF_ROLE_LABELS[s.role]}
                    </span>
                  </label>
                )
              })}
            </div>
          )}
        </div>
      </div>

      {/* Action buttons */}
      <div className="bg-white rounded-xl shadow-sm p-4 mt-4 flex flex-wrap gap-3 justify-end sticky bottom-4">
        <button
          onClick={() => navigate(-1)}
          className="px-4 py-2 border border-gray-300 text-gray-700 rounded-lg hover:bg-gray-50 text-sm font-medium"
        >
          Volver
        </button>
        <button
          onClick={handleSaveDraft}
          disabled={saveMutation.isPending}
          className="inline-flex items-center gap-2 px-4 py-2 border border-gray-400 text-gray-700 rounded-lg hover:bg-gray-100 text-sm font-medium disabled:opacity-50"
        >
          <Save size={16} />
          Guardar borrador
        </button>
        <button
          onClick={handleConfirm}
          disabled={saveMutation.isPending}
          className="inline-flex items-center gap-2 px-4 py-2 bg-green-600 text-white rounded-lg hover:bg-green-700 text-sm font-medium disabled:opacity-50"
        >
          <CheckCircle2 size={16} />
          Confirmar alineación
        </button>
      </div>
    </div>
  )
}
