import { useMemo, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Ban, Plus, Pencil, Trash2, AlertTriangle } from 'lucide-react'

import {
  suspensionsApi, playersApi, teamsApi,
  type PlayerSuspensionDto, type PlayerSuspensionPayload, type PlayerSuspensionUpdatePayload,
  type DeactivationReason,
} from '../services/api'

interface PlayerLite { id: string; name: string; teamId: string; jerseyNumber: number | null }
interface TeamLite { id: string; name: string }

type Mode = 'DATE' | 'MATCHES'

interface FormState {
  playerId: string
  reason: string
  startsAt: string
  endsAt: string
  matchesCount: string   // string for form binding
  matchesRemaining: string
  mode: Mode
}

const emptyForm: FormState = {
  playerId: '',
  reason: '',
  startsAt: new Date().toISOString().slice(0, 10),
  endsAt: '',
  matchesCount: '',
  matchesRemaining: '',
  mode: 'DATE',
}

const deactivationLabel: Record<DeactivationReason, string> = {
  EXPIRED: 'Expirada',
  MATCHES_COMPLETED: 'Cumplida',
  CANCELLED: 'Cancelada',
}

export default function SuspensionsPage() {
  const queryClient = useQueryClient()

  const [activeOnly, setActiveOnly] = useState(false)
  const [teamFilter, setTeamFilter] = useState<string>('')
  const [search, setSearch] = useState('')

  const [showCreate, setShowCreate] = useState(false)
  const [form, setForm] = useState<FormState>(emptyForm)
  const [formError, setFormError] = useState<string | null>(null)

  const [editTarget, setEditTarget] = useState<PlayerSuspensionDto | null>(null)
  const [cancelTarget, setCancelTarget] = useState<PlayerSuspensionDto | null>(null)

  const { data: listData, isLoading } = useQuery({
    queryKey: ['suspensions', { activeOnly, teamFilter }],
    queryFn: () => suspensionsApi.list({
      activeOnly: activeOnly || undefined,
      teamId: teamFilter || undefined,
    }),
  })
  const suspensions: PlayerSuspensionDto[] = listData?.data?.data ?? []

  const { data: playersData } = useQuery({
    queryKey: ['players'],
    queryFn: () => playersApi.getAll(),
  })
  const players: PlayerLite[] = playersData?.data?.data ?? []

  const { data: teamsData } = useQuery({
    queryKey: ['teams'],
    queryFn: teamsApi.getAll,
  })
  const teams: TeamLite[] = teamsData?.data?.data ?? []

  const createMutation = useMutation({
    mutationFn: (payload: PlayerSuspensionPayload) => suspensionsApi.create(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suspensions'] })
      setShowCreate(false)
      setForm(emptyForm)
      setFormError(null)
    },
    onError: (err: unknown) => {
      const ax = err as { response?: { data?: { error?: string } } }
      setFormError(ax.response?.data?.error ?? 'Error al crear la sanción')
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: PlayerSuspensionUpdatePayload }) =>
      suspensionsApi.update(id, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suspensions'] })
      setEditTarget(null)
      setFormError(null)
    },
    onError: (err: unknown) => {
      const ax = err as { response?: { data?: { error?: string } } }
      setFormError(ax.response?.data?.error ?? 'Error al actualizar la sanción')
    },
  })

  const cancelMutation = useMutation({
    mutationFn: (id: string) => suspensionsApi.cancel(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suspensions'] })
      setCancelTarget(null)
    },
  })

  const filtered = useMemo(() => {
    if (!search) return suspensions
    const q = search.toLowerCase()
    return suspensions.filter((s) => s.playerName.toLowerCase().includes(q))
  }, [suspensions, search])

  const openCreate = () => {
    setForm(emptyForm)
    setFormError(null)
    setShowCreate(true)
  }

  const openEdit = (s: PlayerSuspensionDto) => {
    setForm({
      playerId: s.playerId,
      reason: s.reason,
      startsAt: s.startsAt.slice(0, 10),
      endsAt: s.endsAt ? s.endsAt.slice(0, 10) : '',
      matchesCount: s.matchesCount?.toString() ?? '',
      matchesRemaining: s.matchesRemaining?.toString() ?? '',
      mode: s.matchesCount != null ? 'MATCHES' : 'DATE',
    })
    setFormError(null)
    setEditTarget(s)
  }

  const submitCreate = (e: React.FormEvent) => {
    e.preventDefault()
    setFormError(null)
    if (!form.playerId) { setFormError('Seleccioná un jugador'); return }
    if (!form.reason.trim()) { setFormError('Indicá la razón'); return }
    if (form.mode === 'DATE' && !form.endsAt) { setFormError('Fecha de fin requerida'); return }
    if (form.mode === 'MATCHES' && !form.matchesCount) { setFormError('Cantidad de partidos requerida'); return }
    const payload: PlayerSuspensionPayload = {
      playerId: form.playerId,
      reason: form.reason.trim(),
      startsAt: form.startsAt,
      endsAt: form.mode === 'DATE' ? form.endsAt : null,
      matchesCount: form.mode === 'MATCHES' ? Number(form.matchesCount) : null,
    }
    createMutation.mutate(payload)
  }

  const submitEdit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!editTarget) return
    setFormError(null)
    if (!form.reason.trim()) { setFormError('Indicá la razón'); return }
    if (form.mode === 'DATE' && !form.endsAt) { setFormError('Fecha de fin requerida'); return }
    if (form.mode === 'MATCHES' && !form.matchesCount) { setFormError('Cantidad de partidos requerida'); return }
    const payload: PlayerSuspensionUpdatePayload = {
      reason: form.reason.trim(),
      startsAt: form.startsAt,
      endsAt: form.mode === 'DATE' ? form.endsAt : null,
      matchesCount: form.mode === 'MATCHES' ? Number(form.matchesCount) : null,
      matchesRemaining: form.mode === 'MATCHES' && form.matchesRemaining !== ''
        ? Number(form.matchesRemaining)
        : (form.mode === 'MATCHES' ? Number(form.matchesCount) : null),
    }
    updateMutation.mutate({ id: editTarget.id, payload })
  }

  const statusBadge = (s: PlayerSuspensionDto): { label: string; cls: string } => {
    if (s.isActive) return { label: 'Activa', cls: 'bg-red-100 text-red-800' }
    if (s.deactivationReason) {
      const cls = s.deactivationReason === 'CANCELLED'
        ? 'bg-gray-200 text-gray-700'
        : s.deactivationReason === 'EXPIRED'
        ? 'bg-amber-100 text-amber-800'
        : 'bg-green-100 text-green-800'
      return { label: deactivationLabel[s.deactivationReason], cls }
    }
    return { label: 'Inactiva', cls: 'bg-gray-200 text-gray-700' }
  }

  const modeLabel = (s: PlayerSuspensionDto): string => {
    if (s.matchesCount != null) return `${s.matchesRemaining ?? 0} / ${s.matchesCount} partidos`
    if (s.endsAt) return `Hasta ${s.endsAt.slice(0, 10)}`
    return '—'
  }

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Sanciones</h1>
          <p className="text-sm text-gray-500 mt-1">
            Gestioná las suspensiones de jugadores por fecha o por partidos.
          </p>
        </div>
        <button
          onClick={openCreate}
          className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
        >
          <Plus size={20} />
          Nueva sanción
        </button>
      </div>

      <div className="flex flex-wrap items-center gap-3 mb-4">
        <label className="flex items-center gap-2 text-sm text-gray-700">
          <input type="checkbox" checked={activeOnly} onChange={(e) => setActiveOnly(e.target.checked)} />
          Solo activas
        </label>
        <select
          value={teamFilter}
          onChange={(e) => setTeamFilter(e.target.value)}
          className="px-3 py-1.5 border border-gray-300 rounded-lg text-sm"
        >
          <option value="">Todos los equipos</option>
          {teams.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
        </select>
        <input
          type="text"
          placeholder="Buscar por jugador..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="px-3 py-1.5 border border-gray-300 rounded-lg text-sm flex-1 min-w-[200px]"
        />
      </div>

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando sanciones...</div>
      ) : filtered.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Ban size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay sanciones para mostrar.</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl shadow-sm overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Jugador</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Equipo</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Razón</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Desde</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Modo</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Estado</th>
                <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {filtered.map((s) => {
                const badge = statusBadge(s)
                return (
                  <tr key={s.id} className={s.isActive ? '' : 'bg-gray-50 opacity-80'}>
                    <td className="px-6 py-4 font-medium text-gray-900">{s.playerName}</td>
                    <td className="px-6 py-4 text-sm text-gray-700">{s.teamName}</td>
                    <td className="px-6 py-4 text-sm text-gray-700 max-w-xs truncate" title={s.reason}>{s.reason}</td>
                    <td className="px-6 py-4 text-sm text-gray-700">{s.startsAt.slice(0, 10)}</td>
                    <td className="px-6 py-4 text-sm text-gray-700">{modeLabel(s)}</td>
                    <td className="px-6 py-4">
                      <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${badge.cls}`}>{badge.label}</span>
                    </td>
                    <td className="px-6 py-4 text-right">
                      <div className="flex items-center justify-end gap-1">
                        {s.isActive && (
                          <button
                            onClick={() => openEdit(s)}
                            title="Editar"
                            className="p-2 text-primary-600 hover:bg-primary-50 rounded-lg transition-colors"
                          >
                            <Pencil size={16} />
                          </button>
                        )}
                        {s.isActive && (
                          <button
                            onClick={() => setCancelTarget(s)}
                            title="Cancelar"
                            className="p-2 text-red-600 hover:bg-red-50 rounded-lg transition-colors"
                          >
                            <Trash2 size={16} />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}

      {(showCreate || editTarget) && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-xl p-6 max-h-[90vh] overflow-y-auto">
            <h2 className="text-lg font-semibold mb-4">{editTarget ? 'Editar sanción' : 'Nueva sanción'}</h2>
            <form onSubmit={editTarget ? submitEdit : submitCreate} className="space-y-4">
              {!editTarget && (
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Jugador</label>
                  <select
                    value={form.playerId}
                    onChange={(e) => setForm({ ...form, playerId: e.target.value })}
                    required
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                  >
                    <option value="">Seleccionar...</option>
                    {players.map((p) => {
                      const team = teams.find((t) => t.id === p.teamId)
                      return (
                        <option key={p.id} value={p.id}>
                          {p.name} {p.jerseyNumber ? `(#${p.jerseyNumber})` : ''} — {team?.name ?? ''}
                        </option>
                      )
                    })}
                  </select>
                </div>
              )}
              {editTarget && (
                <div className="text-sm text-gray-600">
                  Jugador: <strong>{editTarget.playerName}</strong> ({editTarget.teamName})
                </div>
              )}

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Razón</label>
                <textarea
                  value={form.reason}
                  onChange={(e) => setForm({ ...form, reason: e.target.value })}
                  required
                  rows={2}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                />
              </div>

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Modo</label>
                <div className="flex gap-2">
                  <button type="button"
                    onClick={() => setForm({ ...form, mode: 'DATE' })}
                    className={`px-3 py-1.5 rounded-lg text-sm border ${form.mode === 'DATE' ? 'bg-primary-600 text-white border-primary-600' : 'bg-white text-gray-700 border-gray-300'}`}
                  >Por fecha</button>
                  <button type="button"
                    onClick={() => setForm({ ...form, mode: 'MATCHES' })}
                    className={`px-3 py-1.5 rounded-lg text-sm border ${form.mode === 'MATCHES' ? 'bg-primary-600 text-white border-primary-600' : 'bg-white text-gray-700 border-gray-300'}`}
                  >Por partidos</button>
                </div>
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Desde</label>
                  <input type="date" required value={form.startsAt}
                    onChange={(e) => setForm({ ...form, startsAt: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg" />
                </div>
                {form.mode === 'DATE' ? (
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Hasta</label>
                    <input type="date" required value={form.endsAt}
                      onChange={(e) => setForm({ ...form, endsAt: e.target.value })}
                      className="w-full px-3 py-2 border border-gray-300 rounded-lg" />
                  </div>
                ) : (
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Partidos</label>
                    <input type="number" min={1} required value={form.matchesCount}
                      onChange={(e) => setForm({ ...form, matchesCount: e.target.value })}
                      className="w-full px-3 py-2 border border-gray-300 rounded-lg" />
                  </div>
                )}
              </div>

              {editTarget && form.mode === 'MATCHES' && (
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Partidos restantes (ajuste manual)</label>
                  <input type="number" min={0} value={form.matchesRemaining}
                    onChange={(e) => setForm({ ...form, matchesRemaining: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg" />
                </div>
              )}

              {formError && <div className="bg-red-50 text-red-700 p-3 rounded-lg text-sm">{formError}</div>}

              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => { setShowCreate(false); setEditTarget(null) }}
                  className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                  Cancelar
                </button>
                <button type="submit"
                  disabled={createMutation.isPending || updateMutation.isPending}
                  className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                  {(createMutation.isPending || updateMutation.isPending) ? 'Guardando...' : 'Guardar'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {cancelTarget && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <div className="flex items-start gap-3 mb-4">
              <div className="bg-red-100 rounded-full p-2 flex-shrink-0">
                <AlertTriangle size={24} className="text-red-600" />
              </div>
              <div>
                <h2 className="text-lg font-semibold text-gray-900">¿Cancelar sanción?</h2>
                <p className="text-sm text-gray-500 mt-1">
                  La sanción de <strong>{cancelTarget.playerName}</strong> se marcará como cancelada.
                </p>
              </div>
            </div>
            <div className="flex gap-3">
              <button onClick={() => setCancelTarget(null)}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                Volver
              </button>
              <button onClick={() => cancelMutation.mutate(cancelTarget.id)}
                disabled={cancelMutation.isPending}
                className="flex-1 bg-red-600 text-white py-2 rounded-lg hover:bg-red-700 disabled:opacity-50 text-sm font-medium">
                {cancelMutation.isPending ? 'Cancelando...' : 'Cancelar sanción'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
