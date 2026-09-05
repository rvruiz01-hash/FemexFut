import { useEffect, useMemo, useRef, useState } from 'react'
import { useParams, useNavigate, Link } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import SignatureCanvas from 'react-signature-canvas'
import {
  matchesApi, playersApi, refereeSheetsApi,
  type RefereeEventPayload, type RefereeEventResponse,
  type RefereeEventType, type GoalType, type RefereeSheetResponse, type RefereeSheetStatus,
} from '../services/api'
import { useAuthStore } from '../store/authStore'
import { ArrowLeft, Plus, Pencil, Trash2, FileText, AlertCircle, Lock, Unlock, X, Check, Eraser, Download } from 'lucide-react'

interface PlayerLite {
  id: string
  name: string
  jerseyNumber: number | null
  position: string
}

interface MatchDetail {
  id: string
  homeTeamId: string
  awayTeamId: string
  homeTeamName: string | null
  awayTeamName: string | null
  matchDate: string
  matchday: number | null
  status: string
  refereeUserIds: string[]
}

const STATUS_LABEL: Record<RefereeSheetStatus, string> = {
  PENDING: 'Pendiente',
  IN_REVIEW: 'En revisión',
  CLOSED: 'Cerrada',
  DEFAULT: 'DEFAULT',
}

const STATUS_BADGE: Record<RefereeSheetStatus, string> = {
  PENDING: 'bg-gray-100 text-gray-800',
  IN_REVIEW: 'bg-amber-100 text-amber-800',
  CLOSED: 'bg-green-100 text-green-800',
  DEFAULT: 'bg-red-100 text-red-800',
}

const EVENT_TYPE_LABEL: Record<string, string> = {
  GOAL: 'Gol',
  YELLOW_CARD: 'Tarjeta amarilla',
  RED_CARD: 'Tarjeta roja',
  SECOND_YELLOW: 'Doble amarilla',
  SUBSTITUTION: 'Cambio',
  INJURY: 'Lesión',
  OWN_GOAL: 'Autogol',
  PENALTY_SCORED: 'Penal anotado',
  PENALTY_MISSED: 'Penal fallado',
}

const EVENT_TYPE_OPTIONS: { value: RefereeEventType; label: string }[] = [
  { value: 'GOAL', label: 'Gol' },
  { value: 'YELLOW_CARD', label: 'Tarjeta amarilla' },
  { value: 'RED_CARD', label: 'Tarjeta roja' },
  { value: 'SECOND_YELLOW', label: 'Doble amarilla' },
  { value: 'SUBSTITUTION', label: 'Cambio' },
  { value: 'INJURY', label: 'Lesión' },
]

const HALF_OPTIONS = [
  { value: 1, label: '1T' },
  { value: 2, label: '2T' },
  { value: 3, label: 'Tiempo extra 1' },
  { value: 4, label: 'Tiempo extra 2' },
]

const GOAL_TYPE_OPTIONS: { value: GoalType; label: string }[] = [
  { value: 'NORMAL', label: 'Normal' },
  { value: 'PENALTY', label: 'De penal' },
  { value: 'OWN_GOAL', label: 'Autogol' },
]

export default function RefereeSheetPage() {
  const { matchId } = useParams<{ matchId: string }>()
  const navigate = useNavigate()
  const qc = useQueryClient()
  const user = useAuthStore((s) => s.user)
  const userRole = user?.role
  const currentUserId = user?.id ?? ''
  const isAdmin = userRole === 'ADMIN_L1' || userRole === 'ADMIN_L2' || userRole === 'SUPER_ADMIN'

  const matchQuery = useQuery({
    queryKey: ['match', matchId],
    queryFn: () => matchesApi.getById(matchId!),
    enabled: !!matchId,
  })
  const sheetQuery = useQuery({
    queryKey: ['refereeSheet', matchId],
    queryFn: () => refereeSheetsApi.getByMatch(matchId!),
    enabled: !!matchId,
  })

  const match: MatchDetail | null = matchQuery.data?.data?.data ?? null
  const sheet: RefereeSheetResponse | null = sheetQuery.data?.data?.data ?? null

  const homeQuery = useQuery({
    queryKey: ['teamPlayers', match?.homeTeamId],
    queryFn: () => playersApi.getByTeam(match!.homeTeamId),
    enabled: !!match?.homeTeamId,
  })
  const awayQuery = useQuery({
    queryKey: ['teamPlayers', match?.awayTeamId],
    queryFn: () => playersApi.getByTeam(match!.awayTeamId),
    enabled: !!match?.awayTeamId,
  })

  const homePlayers: PlayerLite[] = homeQuery.data?.data?.data ?? []
  const awayPlayers: PlayerLite[] = awayQuery.data?.data?.data ?? []
  const playersById = useMemo(
    () => Object.fromEntries([...homePlayers, ...awayPlayers].map(p => [p.id, p])),
    [homePlayers, awayPlayers]
  )

  const isAssignedReferee = match?.refereeUserIds.includes(currentUserId) === true
  const canEdit = useMemo(() => {
    if (!sheet) return false
    if (isAdmin) return true
    if (userRole === 'ARBITRO' && isAssignedReferee &&
      (sheet.status === 'PENDING' || sheet.status === 'IN_REVIEW')) return true
    return false
  }, [isAdmin, userRole, isAssignedReferee, sheet])

  const canReopen = isAdmin

  // Tabs
  const [tab, setTab] = useState<'events' | 'summary' | 'signatures' | 'actions'>('events')

  // Mutations
  const refresh = () => qc.invalidateQueries({ queryKey: ['refereeSheet', matchId] })
  const addMut = useMutation({
    mutationFn: (data: RefereeEventPayload) => refereeSheetsApi.addEvent(matchId!, data),
    onSuccess: refresh,
  })
  const updateEventMut = useMutation({
    mutationFn: ({ id, data }: { id: string; data: RefereeEventPayload }) =>
      refereeSheetsApi.updateEvent(matchId!, id, data),
    onSuccess: refresh,
  })
  const deleteEventMut = useMutation({
    mutationFn: (id: string) => refereeSheetsApi.deleteEvent(matchId!, id),
    onSuccess: refresh,
  })
  const updateSheetMut = useMutation({
    mutationFn: (data: { summaryNotes?: string | null; captainHomePlayerId?: string | null; captainAwayPlayerId?: string | null }) =>
      refereeSheetsApi.update(matchId!, data),
    onSuccess: refresh,
  })
  const closeMut = useMutation({
    mutationFn: (data: {
      summaryNotes?: string | null
      captainHomePlayerId?: string | null
      captainAwayPlayerId?: string | null
      signatureReferee?: string | null
      signatureHomeCaptain?: string | null
      signatureAwayCaptain?: string | null
    }) => refereeSheetsApi.close(matchId!, data),
    onSuccess: refresh,
  })
  const signaturesMut = useMutation({
    mutationFn: (data: {
      signatureReferee?: string | null
      signatureHomeCaptain?: string | null
      signatureAwayCaptain?: string | null
    }) => refereeSheetsApi.saveSignatures(matchId!, data),
    onSuccess: refresh,
  })
  const defaultMut = useMutation({
    mutationFn: (reason: string) => refereeSheetsApi.markDefault(matchId!, reason),
    onSuccess: refresh,
  })
  const reopenMut = useMutation({
    mutationFn: () => refereeSheetsApi.reopen(matchId!),
    onSuccess: refresh,
  })

  const [showEventDialog, setShowEventDialog] = useState(false)
  const [editingEvent, setEditingEvent] = useState<RefereeEventResponse | null>(null)
  const [showCloseDialog, setShowCloseDialog] = useState(false)
  const [showDefaultDialog, setShowDefaultDialog] = useState(false)
  const [defaultReason, setDefaultReason] = useState('')

  if (matchQuery.isLoading || sheetQuery.isLoading) {
    return <div className="text-center py-12 text-gray-500">Cargando cédula...</div>
  }
  if (!match || !sheet) {
    return (
      <div className="text-center py-12">
        <p className="text-gray-500">No se encontró el partido o la cédula</p>
        <Link to="/matches" className="text-primary-600 hover:underline mt-2 inline-block">
          Volver a Partidos
        </Link>
      </div>
    )
  }

  return (
    <div className="max-w-5xl mx-auto">
      <button onClick={() => navigate(-1)}
        className="inline-flex items-center gap-1 text-sm text-gray-500 hover:text-gray-700 mb-4">
        <ArrowLeft size={16} /> Volver
      </button>

      {/* Header */}
      <div className="bg-white rounded-xl shadow-sm p-6 mb-4">
        <div className="flex items-start justify-between flex-wrap gap-3">
          <div className="flex items-center gap-3">
            <div className="w-12 h-12 rounded-full bg-primary-600 flex items-center justify-center">
              <FileText size={24} className="text-white" />
            </div>
            <div>
              <h1 className="text-xl font-bold text-gray-900">
                {match.homeTeamName ?? 'Local'} vs {match.awayTeamName ?? 'Visitante'}
              </h1>
              <p className="text-sm text-gray-500">
                {new Date(match.matchDate).toLocaleString('es-MX', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })}
                {match.matchday != null && <> · Jornada {match.matchday}</>}
              </p>
            </div>
          </div>
          <span className={`inline-flex px-3 py-1 text-xs font-medium rounded-full ${STATUS_BADGE[sheet.status]}`}>
            {STATUS_LABEL[sheet.status]}
          </span>
        </div>
        {sheet.lastModifiedAt && (
          <p className="text-xs text-gray-400 mt-3">
            Última modificación: {new Date(sheet.lastModifiedAt).toLocaleString('es-MX')}
            {sheet.adminModifiedAt && (
              <> · Modificado por admin: {new Date(sheet.adminModifiedAt).toLocaleString('es-MX')}</>
            )}
          </p>
        )}
        {!canEdit && (sheet.status === 'PENDING' || sheet.status === 'IN_REVIEW') && (
          <div className="mt-3 text-xs text-amber-700 bg-amber-50 border border-amber-200 rounded p-2 flex items-start gap-2">
            <AlertCircle size={14} className="flex-shrink-0 mt-0.5" />
            Sólo el árbitro asignado al partido (o un administrador) puede editar esta cédula.
          </div>
        )}
      </div>

      {/* Tabs */}
      <div className="bg-white rounded-xl shadow-sm">
        <div className="flex border-b">
          {(['events', 'summary', 'signatures', 'actions'] as const).map(t => (
            <button key={t} onClick={() => setTab(t)}
              className={`px-4 py-3 text-sm font-medium ${tab === t
                ? 'border-b-2 border-primary-600 text-primary-600'
                : 'text-gray-500 hover:text-gray-700'}`}>
              {t === 'events' ? 'Eventos'
                : t === 'summary' ? 'Resumen'
                : t === 'signatures' ? 'Firmas'
                : 'Acciones'}
            </button>
          ))}
        </div>

        {tab === 'events' && (
          <EventsTab
            sheet={sheet}
            match={match}
            playersById={playersById}
            canEdit={canEdit}
            onAdd={() => { setEditingEvent(null); setShowEventDialog(true) }}
            onEdit={(ev) => { setEditingEvent(ev); setShowEventDialog(true) }}
            onDelete={(ev) => deleteEventMut.mutate(ev.id)}
          />
        )}
        {tab === 'summary' && (
          <SummaryTab
            sheet={sheet}
            homePlayers={homePlayers}
            awayPlayers={awayPlayers}
            canEdit={canEdit}
            saving={updateSheetMut.isPending}
            onSave={(notes, ch, ca) => updateSheetMut.mutate({
              summaryNotes: notes || null,
              captainHomePlayerId: ch || null,
              captainAwayPlayerId: ca || null,
            })}
          />
        )}
        {tab === 'signatures' && (
          <SignaturesTab
            sheet={sheet}
            homePlayers={homePlayers}
            awayPlayers={awayPlayers}
            canEdit={canEdit}
            isAdmin={isAdmin}
            saving={signaturesMut.isPending || updateSheetMut.isPending}
            onSaveSignature={(payload) => signaturesMut.mutate(payload)}
            onSaveCaptains={(ch, ca) => updateSheetMut.mutate({
              captainHomePlayerId: ch || null,
              captainAwayPlayerId: ca || null,
            })}
          />
        )}
        {tab === 'actions' && (
          <ActionsTab
            sheet={sheet}
            matchId={matchId!}
            canEdit={canEdit}
            canReopen={canReopen}
            saving={closeMut.isPending || defaultMut.isPending || reopenMut.isPending}
            onCloseSheet={() => setShowCloseDialog(true)}
            onDefault={() => { setDefaultReason(''); setShowDefaultDialog(true) }}
            onReopen={() => reopenMut.mutate()}
            onGotoSignatures={() => setTab('signatures')}
          />
        )}
      </div>

      {/* Event Dialog */}
      {showEventDialog && (
        <EventDialog
          initial={editingEvent}
          match={match}
          homePlayers={homePlayers}
          awayPlayers={awayPlayers}
          onClose={() => { setShowEventDialog(false); setEditingEvent(null) }}
          onSubmit={(data) => {
            if (editingEvent) {
              updateEventMut.mutate({ id: editingEvent.id, data })
            } else {
              addMut.mutate(data)
            }
            setShowEventDialog(false)
            setEditingEvent(null)
          }}
          isLoading={addMut.isPending || updateEventMut.isPending}
        />
      )}

      {/* Close dialog */}
      {showCloseDialog && (
        <CloseDialog
          sheet={sheet}
          homePlayers={homePlayers}
          awayPlayers={awayPlayers}
          isLoading={closeMut.isPending}
          onClose={() => setShowCloseDialog(false)}
          onSubmit={(notes, ch, ca) => {
            closeMut.mutate({ summaryNotes: notes || null, captainHomePlayerId: ch || null, captainAwayPlayerId: ca || null })
            setShowCloseDialog(false)
          }}
        />
      )}

      {/* Default dialog */}
      {showDefaultDialog && (
        <div className="fixed inset-0 bg-black/40 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-xl shadow-lg p-6 w-full max-w-md">
            <div className="flex items-center justify-between mb-4">
              <h2 className="text-lg font-bold">Marcar DEFAULT</h2>
              <button onClick={() => setShowDefaultDialog(false)} className="text-gray-400 hover:text-gray-600">
                <X size={18} />
              </button>
            </div>
            <p className="text-sm text-gray-600 mb-3">
              Usar cuando el partido no se jugó. Indicá el motivo (queda registrado en la cédula).
            </p>
            <textarea value={defaultReason} onChange={(e) => setDefaultReason(e.target.value)}
              className="w-full border rounded-lg p-2 text-sm min-h-[100px]"
              placeholder="Ej: No se presentó el equipo Visitante..." />
            <div className="flex justify-end gap-2 mt-4">
              <button onClick={() => setShowDefaultDialog(false)}
                className="px-4 py-2 text-sm border rounded-lg">Cancelar</button>
              <button
                disabled={!defaultReason.trim() || defaultMut.isPending}
                onClick={() => { defaultMut.mutate(defaultReason.trim()); setShowDefaultDialog(false) }}
                className="px-4 py-2 text-sm bg-red-600 text-white rounded-lg disabled:opacity-50">
                Marcar DEFAULT
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function EventsTab({
  sheet, match, playersById, canEdit, onAdd, onEdit, onDelete,
}: {
  sheet: RefereeSheetResponse
  match: MatchDetail
  playersById: Record<string, PlayerLite>
  canEdit: boolean
  onAdd: () => void
  onEdit: (ev: RefereeEventResponse) => void
  onDelete: (ev: RefereeEventResponse) => void
}) {
  const events = [...sheet.events].sort((a, b) => a.minute - b.minute)
  const teamName = (id: string) =>
    id === match.homeTeamId ? (match.homeTeamName ?? 'Local')
    : id === match.awayTeamId ? (match.awayTeamName ?? 'Visitante')
    : id.substring(0, 8)
  return (
    <div className="p-4">
      <div className="flex items-center justify-between mb-3">
        <h2 className="font-semibold text-gray-800">Eventos del partido</h2>
        {canEdit && (
          <button onClick={onAdd}
            className="inline-flex items-center gap-1 px-3 py-1.5 bg-green-600 text-white rounded-lg hover:bg-green-700 text-sm">
            <Plus size={14} /> Agregar evento
          </button>
        )}
      </div>
      {events.length === 0 ? (
        <p className="text-sm text-gray-500 text-center py-6">Sin eventos cargados</p>
      ) : (
        <div className="space-y-2">
          {events.map(ev => {
            const player = ev.playerId ? playersById[ev.playerId] : null
            const extra = ev.extraPlayerId ? playersById[ev.extraPlayerId] : null
            return (
              <div key={ev.id} className="flex items-center justify-between border rounded-lg p-3">
                <div className="flex-1">
                  <div className="flex items-center gap-2 text-sm">
                    <span className="font-semibold">{EVENT_TYPE_LABEL[ev.type] ?? ev.type}</span>
                    <span className="text-gray-400">·</span>
                    <span className="text-gray-700">{teamName(ev.teamId)}</span>
                    <span className="text-gray-400">·</span>
                    <span className="text-gray-700">Min {ev.minute}</span>
                    {ev.half != null && (
                      <span className="text-xs text-gray-500">
                        ({HALF_OPTIONS.find(h => h.value === ev.half)?.label})
                      </span>
                    )}
                  </div>
                  <div className="text-sm text-gray-600 mt-0.5">
                    {player ? `${player.jerseyNumber ? `#${player.jerseyNumber} ` : ''}${player.name}` : '—'}
                    {ev.type === 'SUBSTITUTION' && extra && (
                      <span> → {extra.jerseyNumber ? `#${extra.jerseyNumber} ` : ''}{extra.name}</span>
                    )}
                    {ev.goalType && ev.type === 'GOAL' && (
                      <span className="text-xs text-gray-500"> · {GOAL_TYPE_OPTIONS.find(g => g.value === ev.goalType)?.label}</span>
                    )}
                  </div>
                  {ev.reason && <div className="text-xs text-gray-500 mt-0.5">Motivo: {ev.reason}</div>}
                </div>
                {canEdit && (
                  <div className="flex items-center gap-1">
                    <button onClick={() => onEdit(ev)}
                      className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded">
                      <Pencil size={14} />
                    </button>
                    <button onClick={() => onDelete(ev)}
                      className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded">
                      <Trash2 size={14} />
                    </button>
                  </div>
                )}
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}

function SummaryTab({
  sheet, homePlayers, awayPlayers, canEdit, saving, onSave,
}: {
  sheet: RefereeSheetResponse
  homePlayers: PlayerLite[]
  awayPlayers: PlayerLite[]
  canEdit: boolean
  saving: boolean
  onSave: (notes: string, ch: string, ca: string) => void
}) {
  const [notes, setNotes] = useState(sheet.summaryNotes ?? '')
  const [ch, setCh] = useState(sheet.captainHomePlayerId ?? '')
  const [ca, setCa] = useState(sheet.captainAwayPlayerId ?? '')
  useEffect(() => {
    setNotes(sheet.summaryNotes ?? '')
    setCh(sheet.captainHomePlayerId ?? '')
    setCa(sheet.captainAwayPlayerId ?? '')
  }, [sheet.id, sheet.syncVersion, sheet.summaryNotes, sheet.captainHomePlayerId, sheet.captainAwayPlayerId])
  return (
    <div className="p-4 space-y-4">
      <div>
        <label className="block text-sm font-medium text-gray-700 mb-1">Observación general del árbitro</label>
        <textarea value={notes} onChange={(e) => setNotes(e.target.value)}
          disabled={!canEdit}
          className="w-full border rounded-lg p-2 text-sm min-h-[120px] disabled:bg-gray-50"
          placeholder="Notas, incidentes, advertencias..." />
      </div>
      <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">Capitán Local</label>
          <select value={ch} onChange={(e) => setCh(e.target.value)} disabled={!canEdit}
            className="w-full border rounded-lg p-2 text-sm bg-white disabled:bg-gray-50">
            <option value="">(sin asignar)</option>
            {homePlayers.map(p => (
              <option key={p.id} value={p.id}>
                {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label className="block text-sm font-medium text-gray-700 mb-1">Capitán Visitante</label>
          <select value={ca} onChange={(e) => setCa(e.target.value)} disabled={!canEdit}
            className="w-full border rounded-lg p-2 text-sm bg-white disabled:bg-gray-50">
            <option value="">(sin asignar)</option>
            {awayPlayers.map(p => (
              <option key={p.id} value={p.id}>
                {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
              </option>
            ))}
          </select>
        </div>
      </div>
      {sheet.defaultReason && (
        <div className="bg-red-50 border border-red-200 rounded p-3 text-sm">
          <p className="font-medium text-red-800">Motivo DEFAULT</p>
          <p className="text-red-700">{sheet.defaultReason}</p>
        </div>
      )}
      {canEdit && (
        <div className="flex justify-end">
          <button onClick={() => onSave(notes, ch, ca)} disabled={saving}
            className="px-4 py-2 bg-primary-600 text-white rounded-lg hover:bg-primary-700 text-sm disabled:opacity-50">
            {saving ? 'Guardando...' : 'Guardar resumen'}
          </button>
        </div>
      )}
    </div>
  )
}

function ActionsTab({
  sheet, matchId, canEdit, canReopen, saving, onCloseSheet, onDefault, onReopen, onGotoSignatures,
}: {
  sheet: RefereeSheetResponse
  matchId: string
  canEdit: boolean
  canReopen: boolean
  saving: boolean
  onCloseSheet: () => void
  onDefault: () => void
  onReopen: () => void
  onGotoSignatures: () => void
}) {
  const isOpen = sheet.status === 'PENDING' || sheet.status === 'IN_REVIEW'
  const isClosed = sheet.status === 'CLOSED' || sheet.status === 'DEFAULT'
  const canDownload = isClosed && !!sheet.pdfUrl
  const [downloading, setDownloading] = useState(false)
  const [downloadError, setDownloadError] = useState<string | null>(null)
  const onDownloadPdf = async () => {
    setDownloading(true)
    setDownloadError(null)
    try {
      const response = await refereeSheetsApi.downloadPdf(matchId)
      const blob = new Blob([response.data], { type: 'application/pdf' })
      const url = window.URL.createObjectURL(blob)
      window.open(url, '_blank')
      setTimeout(() => window.URL.revokeObjectURL(url), 30000)
    } catch {
      setDownloadError('No se pudo descargar el PDF. Probá nuevamente o forzá una modificación de la cédula.')
    } finally {
      setDownloading(false)
    }
  }
  const missing = [
    !sheet.signatureReferee && 'árbitro central',
    !sheet.signatureHomeCaptain && 'capitán local',
    !sheet.signatureAwayCaptain && 'capitán visitante',
  ].filter(Boolean) as string[]
  const canClose = missing.length === 0
  return (
    <div className="p-4 space-y-3">
      {canDownload && (
        <>
          <button onClick={onDownloadPdf} disabled={downloading}
            className="inline-flex items-center gap-2 w-full justify-center px-4 py-2.5 bg-primary-600 text-white rounded-lg hover:bg-primary-700 disabled:opacity-50">
            <Download size={16} /> {downloading ? 'Descargando...' : 'Descargar PDF'}
          </button>
          {downloadError && (
            <p className="text-xs text-red-600 text-center">{downloadError}</p>
          )}
        </>
      )}
      {canEdit && isOpen && (
        <>
          {missing.length > 0 && (
            <div className="text-sm text-amber-800 bg-amber-50 border border-amber-200 rounded p-3 flex items-start gap-2">
              <AlertCircle size={16} className="flex-shrink-0 mt-0.5" />
              <div className="flex-1">
                <p className="font-medium">Faltan firmas para cerrar:</p>
                <p>{missing.join(', ')}</p>
                <button onClick={onGotoSignatures}
                  className="mt-1 underline text-amber-900 hover:text-amber-950">
                  Ir a Firmas
                </button>
              </div>
            </div>
          )}
          <button onClick={onCloseSheet} disabled={saving || !canClose}
            title={canClose ? '' : `Faltan firmas: ${missing.join(', ')}`}
            className="inline-flex items-center gap-2 w-full justify-center px-4 py-2.5 bg-green-600 text-white rounded-lg hover:bg-green-700 disabled:opacity-50 disabled:cursor-not-allowed">
            <Lock size={16} /> Cerrar cédula
          </button>
          <button onClick={onDefault} disabled={saving}
            className="inline-flex items-center gap-2 w-full justify-center px-4 py-2.5 border border-red-300 text-red-700 rounded-lg hover:bg-red-50 disabled:opacity-50">
            Marcar DEFAULT (no se jugó)
          </button>
        </>
      )}
      {canReopen && isClosed && (
        <>
          <button onClick={onReopen} disabled={saving}
            className="inline-flex items-center gap-2 w-full justify-center px-4 py-2.5 bg-amber-600 text-white rounded-lg hover:bg-amber-700 disabled:opacity-50">
            <Unlock size={16} /> Reabrir cédula
          </button>
          <p className="text-xs text-gray-500 text-center">
            Al reabrir, la cédula vuelve a IN_REVIEW. Queda registrado quién y cuándo.
          </p>
        </>
      )}
      {!canEdit && !canReopen && (
        <p className="text-sm text-gray-500 text-center py-4">Sin acciones disponibles para tu rol.</p>
      )}
    </div>
  )
}

function EventDialog({
  initial, match, homePlayers, awayPlayers, onClose, onSubmit, isLoading,
}: {
  initial: RefereeEventResponse | null
  match: MatchDetail
  homePlayers: PlayerLite[]
  awayPlayers: PlayerLite[]
  onClose: () => void
  onSubmit: (data: RefereeEventPayload) => void
  isLoading: boolean
}) {
  const [type, setType] = useState<RefereeEventType>(initial?.type ?? 'GOAL')
  const [teamId, setTeamId] = useState<string>(initial?.teamId ?? match.homeTeamId)
  const [playerId, setPlayerId] = useState<string>(initial?.playerId ?? '')
  const [extraPlayerId, setExtraPlayerId] = useState<string>(initial?.extraPlayerId ?? '')
  const [minute, setMinute] = useState<string>(initial ? String(initial.minute) : '')
  const [half, setHalf] = useState<number>(initial?.half ?? 1)
  const [reason, setReason] = useState<string>(initial?.reason ?? '')
  const [goalType, setGoalType] = useState<GoalType>(initial?.goalType ?? 'NORMAL')

  const players = teamId === match.homeTeamId ? homePlayers
    : teamId === match.awayTeamId ? awayPlayers : []

  const valid =
    !!minute && !isNaN(parseInt(minute)) &&
    !!teamId &&
    !!playerId &&
    (type !== 'SUBSTITUTION' || !!extraPlayerId)

  return (
    <div className="fixed inset-0 bg-black/40 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-xl shadow-lg p-6 w-full max-w-lg max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-bold">{initial ? 'Editar evento' : 'Agregar evento'}</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600"><X size={18} /></button>
        </div>
        <div className="space-y-3 text-sm">
          <div>
            <label className="block font-medium text-gray-700 mb-1">Tipo</label>
            <select value={type} onChange={(e) => setType(e.target.value as RefereeEventType)}
              className="w-full border rounded-lg p-2 bg-white">
              {EVENT_TYPE_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
          </div>
          <div>
            <label className="block font-medium text-gray-700 mb-1">Equipo</label>
            <select value={teamId} onChange={(e) => { setTeamId(e.target.value); setPlayerId(''); setExtraPlayerId('') }}
              className="w-full border rounded-lg p-2 bg-white">
              <option value={match.homeTeamId}>{match.homeTeamName ?? 'Local'}</option>
              <option value={match.awayTeamId}>{match.awayTeamName ?? 'Visitante'}</option>
            </select>
          </div>
          <div>
            <label className="block font-medium text-gray-700 mb-1">
              {type === 'SUBSTITUTION' ? 'Jugador que SALE' : 'Jugador'}
            </label>
            <select value={playerId} onChange={(e) => setPlayerId(e.target.value)}
              className="w-full border rounded-lg p-2 bg-white">
              <option value="">(elegir)</option>
              {players.map(p => (
                <option key={p.id} value={p.id}>
                  {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
                </option>
              ))}
            </select>
          </div>
          {type === 'SUBSTITUTION' && (
            <div>
              <label className="block font-medium text-gray-700 mb-1">Jugador que ENTRA</label>
              <select value={extraPlayerId} onChange={(e) => setExtraPlayerId(e.target.value)}
                className="w-full border rounded-lg p-2 bg-white">
                <option value="">(elegir)</option>
                {players.filter(p => p.id !== playerId).map(p => (
                  <option key={p.id} value={p.id}>
                    {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
                  </option>
                ))}
              </select>
            </div>
          )}
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="block font-medium text-gray-700 mb-1">Minuto</label>
              <input type="number" min={0} value={minute} onChange={(e) => setMinute(e.target.value)}
                className="w-full border rounded-lg p-2" />
            </div>
            <div>
              <label className="block font-medium text-gray-700 mb-1">Período</label>
              <select value={half} onChange={(e) => setHalf(parseInt(e.target.value))}
                className="w-full border rounded-lg p-2 bg-white">
                {HALF_OPTIONS.map(h => <option key={h.value} value={h.value}>{h.label}</option>)}
              </select>
            </div>
          </div>
          {type === 'GOAL' && (
            <div>
              <label className="block font-medium text-gray-700 mb-1">Tipo de gol</label>
              <select value={goalType} onChange={(e) => setGoalType(e.target.value as GoalType)}
                className="w-full border rounded-lg p-2 bg-white">
                {GOAL_TYPE_OPTIONS.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            </div>
          )}
          {(type === 'YELLOW_CARD' || type === 'RED_CARD' || type === 'INJURY') && (
            <div>
              <label className="block font-medium text-gray-700 mb-1">Motivo (opcional)</label>
              <input value={reason} onChange={(e) => setReason(e.target.value)}
                className="w-full border rounded-lg p-2" placeholder="Ej: juego brusco" />
            </div>
          )}
        </div>
        <div className="flex justify-end gap-2 mt-4">
          <button onClick={onClose} className="px-4 py-2 text-sm border rounded-lg">Cancelar</button>
          <button
            disabled={!valid || isLoading}
            onClick={() => onSubmit({
              type, teamId,
              playerId: playerId || null,
              minute: parseInt(minute),
              half,
              extraPlayerId: type === 'SUBSTITUTION' ? (extraPlayerId || null) : null,
              reason: reason.trim() ? reason.trim() : null,
              goalType: type === 'GOAL' ? goalType : null,
            })}
            className="px-4 py-2 text-sm bg-primary-600 text-white rounded-lg disabled:opacity-50">
            {isLoading ? 'Guardando...' : (initial ? 'Guardar' : 'Agregar')}
          </button>
        </div>
      </div>
    </div>
  )
}

function CloseDialog({
  sheet, homePlayers, awayPlayers, isLoading, onClose, onSubmit,
}: {
  sheet: RefereeSheetResponse
  homePlayers: PlayerLite[]
  awayPlayers: PlayerLite[]
  isLoading: boolean
  onClose: () => void
  onSubmit: (notes: string, ch: string, ca: string) => void
}) {
  const [notes, setNotes] = useState(sheet.summaryNotes ?? '')
  const [ch, setCh] = useState(sheet.captainHomePlayerId ?? '')
  const [ca, setCa] = useState(sheet.captainAwayPlayerId ?? '')
  return (
    <div className="fixed inset-0 bg-black/40 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-xl shadow-lg p-6 w-full max-w-lg max-h-[90vh] overflow-y-auto">
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-bold">Cerrar cédula</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600"><X size={18} /></button>
        </div>
        <p className="text-sm text-gray-600 mb-3">
          Al cerrar, la cédula no podrá editarse salvo por un administrador.
        </p>
        <div className="space-y-3 text-sm">
          <div>
            <label className="block font-medium text-gray-700 mb-1">Observación general (opcional)</label>
            <textarea value={notes} onChange={(e) => setNotes(e.target.value)}
              className="w-full border rounded-lg p-2 min-h-[80px]" />
          </div>
          <div>
            <label className="block font-medium text-gray-700 mb-1">Capitán Local</label>
            <select value={ch} onChange={(e) => setCh(e.target.value)} className="w-full border rounded-lg p-2 bg-white">
              <option value="">(sin asignar)</option>
              {homePlayers.map(p => (
                <option key={p.id} value={p.id}>
                  {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label className="block font-medium text-gray-700 mb-1">Capitán Visitante</label>
            <select value={ca} onChange={(e) => setCa(e.target.value)} className="w-full border rounded-lg p-2 bg-white">
              <option value="">(sin asignar)</option>
              {awayPlayers.map(p => (
                <option key={p.id} value={p.id}>
                  {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
                </option>
              ))}
            </select>
          </div>
        </div>
        <div className="flex justify-end gap-2 mt-4">
          <button onClick={onClose} className="px-4 py-2 text-sm border rounded-lg">Cancelar</button>
          <button disabled={isLoading}
            onClick={() => onSubmit(notes, ch, ca)}
            className="px-4 py-2 text-sm bg-green-600 text-white rounded-lg disabled:opacity-50">
            {isLoading ? 'Cerrando...' : 'Cerrar cédula'}
          </button>
        </div>
      </div>
    </div>
  )
}

// ── D-2: Signatures ──

function SignaturesTab({
  sheet, homePlayers, awayPlayers, canEdit, isAdmin, saving, onSaveSignature, onSaveCaptains,
}: {
  sheet: RefereeSheetResponse
  homePlayers: PlayerLite[]
  awayPlayers: PlayerLite[]
  canEdit: boolean
  isAdmin: boolean
  saving: boolean
  onSaveSignature: (payload: {
    signatureReferee?: string | null
    signatureHomeCaptain?: string | null
    signatureAwayCaptain?: string | null
  }) => void
  onSaveCaptains: (ch: string, ca: string) => void
}) {
  const [ch, setCh] = useState(sheet.captainHomePlayerId ?? '')
  const [ca, setCa] = useState(sheet.captainAwayPlayerId ?? '')
  useEffect(() => {
    setCh(sheet.captainHomePlayerId ?? '')
    setCa(sheet.captainAwayPlayerId ?? '')
  }, [sheet.id, sheet.syncVersion])

  // CLOSED/DEFAULT: solo admin puede modificar firmas existentes.
  const editable = canEdit && (sheet.status === 'PENDING' || sheet.status === 'IN_REVIEW' || isAdmin)
  const captainsDirty = ch !== (sheet.captainHomePlayerId ?? '') || ca !== (sheet.captainAwayPlayerId ?? '')

  return (
    <div className="p-4 space-y-4">
      <p className="text-xs text-gray-500">
        Cada firma se dibuja con el mouse o el dedo. Primero seleccioná el capitán; después firmá y guardá. Se requieren las 3 firmas para cerrar la cédula con estado CERRADA.
      </p>

      <SignaturePanel
        title="Firma del Árbitro Central"
        existing={sheet.signatureReferee}
        editable={editable}
        saving={saving}
        onSave={(b64) => onSaveSignature({ signatureReferee: b64 })}
      />

      <div className="border rounded-lg p-4 space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="font-semibold text-gray-800">Capitán Local</h3>
          {sheet.signatureHomeCaptain && (
            <span className="inline-flex items-center gap-1 text-xs text-green-700">
              <Check size={14} /> Firmada
            </span>
          )}
        </div>
        <select value={ch} onChange={(e) => setCh(e.target.value)}
          disabled={!editable}
          className="w-full border rounded-lg p-2 text-sm bg-white disabled:bg-gray-50">
          <option value="">(elegir capitán)</option>
          {homePlayers.map(p => (
            <option key={p.id} value={p.id}>
              {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
            </option>
          ))}
        </select>
        <SignaturePanel
          title=""
          existing={sheet.signatureHomeCaptain}
          editable={editable && !!ch}
          saving={saving}
          disabledReason={!ch ? 'Elegí el capitán antes de firmar' : undefined}
          onSave={(b64) => onSaveSignature({ signatureHomeCaptain: b64 })}
        />
      </div>

      <div className="border rounded-lg p-4 space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="font-semibold text-gray-800">Capitán Visitante</h3>
          {sheet.signatureAwayCaptain && (
            <span className="inline-flex items-center gap-1 text-xs text-green-700">
              <Check size={14} /> Firmada
            </span>
          )}
        </div>
        <select value={ca} onChange={(e) => setCa(e.target.value)}
          disabled={!editable}
          className="w-full border rounded-lg p-2 text-sm bg-white disabled:bg-gray-50">
          <option value="">(elegir capitán)</option>
          {awayPlayers.map(p => (
            <option key={p.id} value={p.id}>
              {p.jerseyNumber ? `#${p.jerseyNumber} ` : ''}{p.name}
            </option>
          ))}
        </select>
        <SignaturePanel
          title=""
          existing={sheet.signatureAwayCaptain}
          editable={editable && !!ca}
          saving={saving}
          disabledReason={!ca ? 'Elegí el capitán antes de firmar' : undefined}
          onSave={(b64) => onSaveSignature({ signatureAwayCaptain: b64 })}
        />
      </div>

      {editable && captainsDirty && (
        <div className="flex justify-end">
          <button onClick={() => onSaveCaptains(ch, ca)} disabled={saving}
            className="px-4 py-2 bg-primary-600 text-white rounded-lg hover:bg-primary-700 text-sm disabled:opacity-50">
            {saving ? 'Guardando...' : 'Guardar capitanes'}
          </button>
        </div>
      )}
    </div>
  )
}

function SignaturePanel({
  title, existing, editable, saving, disabledReason, onSave,
}: {
  title: string
  existing: string | null
  editable: boolean
  saving: boolean
  disabledReason?: string
  onSave: (b64: string) => void
}) {
  const sigPad = useRef<SignatureCanvas | null>(null)
  const [replacing, setReplacing] = useState(false)
  const showCanvas = !existing || replacing

  const handleClear = () => sigPad.current?.clear()
  const handleSave = () => {
    if (!sigPad.current || sigPad.current.isEmpty()) return
    // Use toDataURL on the trimmed canvas for tighter image.
    const dataUrl = sigPad.current.getCanvas().toDataURL('image/png')
    onSave(dataUrl)
    setReplacing(false)
  }

  return (
    <div className="border rounded-lg p-3 bg-gray-50">
      {title && <h3 className="font-semibold text-gray-800 mb-2">{title}</h3>}
      {!showCanvas && existing && (
        <>
          <img src={existing} alt="firma" className="border bg-white rounded max-h-[150px]" />
          {editable && (
            <div className="mt-2">
              <button onClick={() => setReplacing(true)}
                className="text-sm text-primary-600 hover:underline">
                Reemplazar firma
              </button>
            </div>
          )}
        </>
      )}
      {showCanvas && (
        <>
          <div className="bg-white border rounded">
            <SignatureCanvas
              ref={sigPad}
              canvasProps={{ width: 500, height: 150, className: 'w-full h-[150px] rounded' }}
              penColor="black"
            />
          </div>
          <div className="flex items-center gap-2 mt-2">
            <button onClick={handleClear} disabled={!editable}
              className="inline-flex items-center gap-1 px-3 py-1.5 text-sm border rounded-lg disabled:opacity-50">
              <Eraser size={14} /> Limpiar
            </button>
            <button onClick={handleSave} disabled={!editable || saving}
              title={disabledReason}
              className="inline-flex items-center gap-1 px-3 py-1.5 text-sm bg-green-600 text-white rounded-lg disabled:opacity-50 disabled:cursor-not-allowed">
              <Check size={14} /> Guardar firma
            </button>
            {existing && replacing && (
              <button onClick={() => setReplacing(false)}
                className="text-xs text-gray-500 hover:text-gray-700">
                Cancelar
              </button>
            )}
            {disabledReason && (
              <span className="text-xs text-gray-500">{disabledReason}</span>
            )}
          </div>
        </>
      )}
    </div>
  )
}
