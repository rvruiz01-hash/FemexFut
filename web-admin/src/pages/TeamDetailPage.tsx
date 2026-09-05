import { useState } from 'react'
import { useParams, Link } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  teamsApi, playersApi, teamStaffApi, suspensionsApi,
  TEAM_STAFF_ROLE_LABELS, TEAM_STAFF_ROLE_COLORS,
  type TeamStaffRole, type TeamStaffMember, type TeamStaffPayload,
  type PlayerSuspensionDto,
} from '../services/api'
import { ArrowLeft, Shield, Users, Briefcase, Plus, Pencil, Trash2 } from 'lucide-react'
import { useAuthStore } from '../store/authStore'
import type { Player } from '../types'

// El tipo Team del backend incluye dtUserId (ver TeamsPage). El de types/index.ts está
// desactualizado, pero acá lo usamos sólo para los campos que importan a esta página.
interface TeamDetail {
  id: string
  name: string
  shortName: string | null
  logoUrl: string | null
  colors: { primary: string; secondary: string } | null
  dtUserId: string | null
}

const positionLabel: Record<string, string> = {
  GK: 'Portero', DEF: 'Defensa', MID: 'Mediocampista', FWD: 'Delantero',
}
const positionColor: Record<string, string> = {
  GK: 'bg-yellow-100 text-yellow-800',
  DEF: 'bg-blue-100 text-blue-800',
  MID: 'bg-green-100 text-green-800',
  FWD: 'bg-red-100 text-red-800',
}

const ALL_ROLES: TeamStaffRole[] = [
  'DIRECTOR_TECNICO', 'AUXILIAR_TECNICO', 'PREPARADOR_FISICO',
  'ENTRENADOR_PORTEROS', 'MEDICO', 'FISIOTERAPEUTA', 'DELEGADO', 'UTILERO',
]

type Tab = 'plantilla' | 'staff'

export default function TeamDetailPage() {
  const { id } = useParams<{ id: string }>()
  const user = useAuthStore((s) => s.user)
  const userRole = user?.role
  const isAdmin = userRole === 'ADMIN_L1' || userRole === 'ADMIN_L2' || userRole === 'SUPER_ADMIN'

  const [tab, setTab] = useState<Tab>('plantilla')

  const { data: teamData, isLoading: teamLoading } = useQuery({
    queryKey: ['team', id],
    queryFn: () => teamsApi.getById(id!),
    enabled: !!id,
  })

  const { data: playersData, isLoading: playersLoading } = useQuery({
    queryKey: ['teamPlayers', id],
    queryFn: () => playersApi.getByTeam(id!),
    enabled: !!id,
  })

  const { data: suspensionsData } = useQuery({
    queryKey: ['suspensions', { activeOnly: true, teamId: id }],
    queryFn: () => suspensionsApi.list({ activeOnly: true, teamId: id! }),
    enabled: !!id,
  })

  const team: TeamDetail | null = teamData?.data?.data ?? null
  const players: Player[] = playersData?.data?.data ?? []
  const teamSuspensions: PlayerSuspensionDto[] = suspensionsData?.data?.data ?? []
  const suspendedPlayerIds = new Set(teamSuspensions.map((s) => s.playerId))

  const isDtOfThisTeam = !!(user && team && team.dtUserId === user.id)
  const canMutateStaff = isAdmin || isDtOfThisTeam

  const isLoading = teamLoading || playersLoading

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-20">
        <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-primary-600" />
      </div>
    )
  }

  if (!team) {
    return (
      <div className="text-center py-20">
        <p className="text-gray-500">Equipo no encontrado</p>
        <Link to="/teams" className="text-primary-600 hover:underline mt-2 inline-block">
          Volver a Equipos
        </Link>
      </div>
    )
  }

  const grouped = {
    GK: players.filter((p) => p.position === 'GK'),
    DEF: players.filter((p) => p.position === 'DEF'),
    MID: players.filter((p) => p.position === 'MID'),
    FWD: players.filter((p) => p.position === 'FWD'),
  }

  return (
    <div>
      <Link
        to="/teams"
        className="inline-flex items-center gap-1 text-sm text-gray-500 hover:text-gray-700 mb-6"
      >
        <ArrowLeft size={16} />
        Volver a Equipos
      </Link>

      <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
        <div className="flex items-center gap-4">
          <div
            className="w-16 h-16 rounded-full flex items-center justify-center"
            style={{ backgroundColor: team.colors?.primary || '#4CAF50' }}
          >
            <Shield size={32} className="text-white" />
          </div>
          <div>
            <h1 className="text-2xl font-bold text-gray-900">{team.name}</h1>
            <div className="flex items-center gap-3 mt-1">
              {team.shortName && (
                <span className="text-sm text-gray-500">{team.shortName}</span>
              )}
              <span className="text-sm text-gray-400">{players.length} jugadores</span>
            </div>
          </div>
        </div>
      </div>

      {/* Tabs */}
      <div className="border-b border-gray-200 mb-4 flex gap-1">
        <button
          onClick={() => setTab('plantilla')}
          className={`px-4 py-2 text-sm font-medium border-b-2 -mb-px transition-colors flex items-center gap-2 ${
            tab === 'plantilla'
              ? 'border-primary-600 text-primary-700'
              : 'border-transparent text-gray-500 hover:text-gray-700'
          }`}
        >
          <Users size={16} />
          Plantilla
        </button>
        <button
          onClick={() => setTab('staff')}
          className={`px-4 py-2 text-sm font-medium border-b-2 -mb-px transition-colors flex items-center gap-2 ${
            tab === 'staff'
              ? 'border-primary-600 text-primary-700'
              : 'border-transparent text-gray-500 hover:text-gray-700'
          }`}
        >
          <Briefcase size={16} />
          Cuerpo Técnico
        </button>
      </div>

      {tab === 'plantilla' ? (
        players.length === 0 ? (
          <div className="bg-white rounded-xl shadow-sm p-12 text-center">
            <Users size={40} className="mx-auto text-gray-300 mb-3" />
            <p className="text-gray-500">No hay jugadores registrados en este equipo</p>
          </div>
        ) : (
          <div className="space-y-6">
            {Object.entries(grouped).map(([pos, list]) =>
              list.length > 0 ? (
                <div key={pos}>
                  <h3 className="text-sm font-medium text-gray-500 uppercase mb-2">
                    {positionLabel[pos]} ({list.length})
                  </h3>
                  <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
                    {list.map((player) => (
                      <div
                        key={player.id}
                        className="bg-white rounded-lg shadow-sm p-4 flex items-center gap-3 hover:shadow-md transition-shadow"
                      >
                        <div className="w-10 h-10 bg-gray-100 rounded-full flex items-center justify-center text-sm font-bold text-gray-600">
                          {player.jerseyNumber ?? '-'}
                        </div>
                        <div className="flex-1 min-w-0">
                          <p className="font-medium text-gray-900 truncate">{player.name}</p>
                          <div className="flex items-center gap-1 flex-wrap">
                            <span
                              className={`inline-flex px-2 py-0.5 text-xs font-medium rounded-full ${positionColor[player.position]}`}
                            >
                              {positionLabel[player.position]}
                            </span>
                            {suspendedPlayerIds.has(player.id) && (
                              <span className="inline-flex px-2 py-0.5 text-xs font-medium rounded-full bg-red-100 text-red-700">
                                Suspendido
                              </span>
                            )}
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              ) : null
            )}
          </div>
        )
      ) : (
        <StaffSection teamId={team.id} canMutate={canMutateStaff} />
      )}
    </div>
  )
}

function StaffSection({ teamId, canMutate }: { teamId: string; canMutate: boolean }) {
  const queryClient = useQueryClient()
  const [showCreate, setShowCreate] = useState(false)
  const [editStaff, setEditStaff] = useState<TeamStaffMember | null>(null)
  const [deleteConfirmId, setDeleteConfirmId] = useState<string | null>(null)

  const { data, isLoading } = useQuery({
    queryKey: ['teamStaff', teamId],
    queryFn: () => teamStaffApi.getByTeam(teamId),
  })

  const staff: TeamStaffMember[] = data?.data?.data ?? []

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['teamStaff', teamId] })

  const createMutation = useMutation({
    mutationFn: (d: TeamStaffPayload) => teamStaffApi.create(teamId, d),
    onSuccess: () => { invalidate(); setShowCreate(false) },
  })
  const updateMutation = useMutation({
    mutationFn: ({ id, d }: { id: string; d: TeamStaffPayload }) => teamStaffApi.update(teamId, id, d),
    onSuccess: () => { invalidate(); setEditStaff(null) },
  })
  const deleteMutation = useMutation({
    mutationFn: (id: string) => teamStaffApi.delete(teamId, id),
    onSuccess: () => { invalidate(); setDeleteConfirmId(null) },
  })

  return (
    <div>
      <div className="flex items-center justify-between mb-3">
        <p className="text-sm text-gray-500">{staff.length} miembros del cuerpo técnico</p>
        {canMutate && (
          <button
            onClick={() => setShowCreate(true)}
            className="flex items-center gap-1.5 bg-primary-600 hover:bg-primary-700 text-white px-3 py-1.5 rounded-lg text-sm transition-colors"
          >
            <Plus size={16} />
            Nuevo
          </button>
        )}
      </div>

      {isLoading ? (
        <div className="text-center py-8 text-gray-500">Cargando...</div>
      ) : staff.length === 0 ? (
        <div className="bg-white rounded-xl shadow-sm p-12 text-center">
          <Briefcase size={40} className="mx-auto text-gray-300 mb-3" />
          <p className="text-gray-500">No hay miembros del cuerpo técnico</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl shadow-sm overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50">
              <tr>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Nombre</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase">Rol</th>
                <th className="px-6 py-3"></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {staff.map((m) => (
                <tr key={m.id} className="hover:bg-gray-50">
                  <td className="px-6 py-4 text-sm text-gray-900">{m.name}</td>
                  <td className="px-6 py-4">
                    <span className={`inline-flex px-2 py-0.5 text-xs font-medium rounded-full ${TEAM_STAFF_ROLE_COLORS[m.role]}`}>
                      {TEAM_STAFF_ROLE_LABELS[m.role]}
                    </span>
                  </td>
                  <td className="px-6 py-4">
                    {canMutate && (
                      <div className="flex gap-2 justify-end">
                        <button onClick={() => setEditStaff(m)}
                          className="p-1.5 text-gray-400 hover:text-primary-600 hover:bg-primary-50 rounded-lg">
                          <Pencil size={15} />
                        </button>
                        <button onClick={() => setDeleteConfirmId(m.id)}
                          className="p-1.5 text-gray-400 hover:text-red-600 hover:bg-red-50 rounded-lg">
                          <Trash2 size={15} />
                        </button>
                      </div>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {showCreate && (
        <StaffFormModal
          title="Nuevo miembro del cuerpo técnico"
          initial={{ name: '', role: 'DIRECTOR_TECNICO' }}
          isLoading={createMutation.isPending}
          onClose={() => setShowCreate(false)}
          onSubmit={(d) => createMutation.mutate(d)}
        />
      )}

      {editStaff && (
        <StaffFormModal
          title="Editar miembro"
          initial={{ name: editStaff.name, role: editStaff.role, photoUrl: editStaff.photoUrl ?? undefined }}
          isLoading={updateMutation.isPending}
          onClose={() => setEditStaff(null)}
          onSubmit={(d) => updateMutation.mutate({ id: editStaff.id, d })}
        />
      )}

      {deleteConfirmId && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-sm p-6">
            <h2 className="text-lg font-semibold mb-2">¿Eliminar miembro?</h2>
            <p className="text-gray-500 text-sm mb-6">Esta acción no se puede deshacer.</p>
            <div className="flex gap-3">
              <button onClick={() => setDeleteConfirmId(null)}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">Cancelar</button>
              <button onClick={() => deleteMutation.mutate(deleteConfirmId)} disabled={deleteMutation.isPending}
                className="flex-1 bg-red-600 text-white py-2 rounded-lg hover:bg-red-700 disabled:opacity-50 text-sm font-medium">
                {deleteMutation.isPending ? 'Eliminando...' : 'Eliminar'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function StaffFormModal({ title, initial, isLoading, onClose, onSubmit }: {
  title: string
  initial: TeamStaffPayload
  isLoading: boolean
  onClose: () => void
  onSubmit: (d: TeamStaffPayload) => void
}) {
  const [name, setName] = useState(initial.name)
  const [role, setRole] = useState<TeamStaffRole>(initial.role)

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
        <h2 className="text-lg font-semibold mb-4">{title}</h2>
        <form
          onSubmit={(e) => { e.preventDefault(); if (name.trim()) onSubmit({ name: name.trim(), role }) }}
          className="space-y-4"
        >
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Nombre completo</label>
            <input type="text" value={name} onChange={e => setName(e.target.value)} required
              className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Rol</label>
            <select value={role} onChange={e => setRole(e.target.value as TeamStaffRole)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none">
              {ALL_ROLES.map(r => <option key={r} value={r}>{TEAM_STAFF_ROLE_LABELS[r]}</option>)}
            </select>
          </div>
          <div className="flex gap-3 pt-2">
            <button type="button" onClick={onClose}
              className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">Cancelar</button>
            <button type="submit" disabled={isLoading || !name.trim()}
              className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
              {isLoading ? 'Guardando...' : 'Guardar'}
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}
