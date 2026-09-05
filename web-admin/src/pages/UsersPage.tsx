import { useMemo, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import {
  UserCog, Plus, Pencil, Power, Trash2, Trophy, AlertTriangle, X,
} from 'lucide-react'

import {
  usersApi,
  tournamentsApi,
  type CreateUserPayload,
  type UpdateUserPayload,
  type UserRoleManaged,
} from '../services/api'
import { useAuthStore } from '../store/authStore'

interface ManagedUser {
  id: string
  name: string
  email: string
  role: UserRoleManaged
  isActive: boolean
  licenseNumber: string | null
  parentUserId: string | null
  createdAt: string
  createdBy: string | null
  tournamentIds: string[]
}

interface Tournament {
  id: string
  name: string
}

type Filter = 'ALL' | UserRoleManaged

const roleLabel: Record<UserRoleManaged, string> = {
  ADMIN_L2: 'L2',
  DT: 'DT',
  ARBITRO: 'Árbitro',
  VISOR: 'Visor',
}

const roleBadgeClass: Record<UserRoleManaged, string> = {
  ADMIN_L2: 'bg-purple-100 text-purple-800',
  DT: 'bg-blue-100 text-blue-800',
  ARBITRO: 'bg-orange-100 text-orange-800',
  VISOR: 'bg-gray-200 text-gray-800',
}

interface CreateForm {
  name: string
  email: string
  password: string
  role: UserRoleManaged
  licenseNumber: string
  tournamentIds: string[]
}

const emptyCreateForm: CreateForm = {
  name: '', email: '', password: '',
  role: 'DT', licenseNumber: '', tournamentIds: [],
}

interface EditForm {
  name: string
  email: string
  password: string
  licenseNumber: string
}

export default function UsersPage() {
  const queryClient = useQueryClient()
  const currentUser = useAuthStore((s) => s.user)
  const impersonation = useAuthStore((s) => s.impersonation)

  // Si soy SUPER_ADMIN impersonando, lo tratamos como L1 a efectos de la UI.
  const effectiveRole: 'ADMIN_L1' | 'ADMIN_L2' | 'OTHER' =
    currentUser?.role === 'SUPER_ADMIN' && impersonation
      ? 'ADMIN_L1'
      : currentUser?.role === 'ADMIN_L1'
      ? 'ADMIN_L1'
      : currentUser?.role === 'ADMIN_L2'
      ? 'ADMIN_L2'
      : 'OTHER'

  const [filter, setFilter] = useState<Filter>('ALL')
  const [showCreate, setShowCreate] = useState(false)
  const [createForm, setCreateForm] = useState<CreateForm>(emptyCreateForm)
  const [createError, setCreateError] = useState<string | null>(null)

  const [editTarget, setEditTarget] = useState<ManagedUser | null>(null)
  const [editForm, setEditForm] = useState<EditForm>({ name: '', email: '', password: '', licenseNumber: '' })
  const [editError, setEditError] = useState<string | null>(null)

  const [deleteTarget, setDeleteTarget] = useState<ManagedUser | null>(null)

  const [visorTarget, setVisorTarget] = useState<ManagedUser | null>(null)
  const [visorSelected, setVisorSelected] = useState<string[]>([])

  // ── Queries ──
  const { data: usersData, isLoading } = useQuery({
    queryKey: ['admin-users'],
    queryFn: usersApi.getAll,
    enabled: effectiveRole !== 'OTHER',
  })
  const users: ManagedUser[] = usersData?.data?.data ?? []

  const { data: tournamentsData } = useQuery({
    queryKey: ['tournaments'],
    queryFn: tournamentsApi.getAll,
    enabled: effectiveRole !== 'OTHER',
  })
  const tournaments: Tournament[] = tournamentsData?.data?.data ?? []

  // ── Mutations ──
  const createMutation = useMutation({
    mutationFn: (payload: CreateUserPayload) => usersApi.create(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin-users'] })
      setShowCreate(false)
      setCreateForm(emptyCreateForm)
      setCreateError(null)
    },
    onError: (err: unknown) => {
      const ax = err as { response?: { data?: { error?: string } } }
      setCreateError(ax.response?.data?.error ?? 'Error al crear el usuario')
    },
  })

  const updateMutation = useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: UpdateUserPayload }) => usersApi.update(id, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin-users'] })
      setEditTarget(null)
      setEditError(null)
    },
    onError: (err: unknown) => {
      const ax = err as { response?: { data?: { error?: string } } }
      setEditError(ax.response?.data?.error ?? 'Error al actualizar el usuario')
    },
  })

  const toggleMutation = useMutation({
    mutationFn: (id: string) => usersApi.toggleActive(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin-users'] }),
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => usersApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin-users'] })
      setDeleteTarget(null)
    },
  })

  const visorMutation = useMutation({
    mutationFn: ({ id, ids }: { id: string; ids: string[] }) => usersApi.assignVisorTournaments(id, ids),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin-users'] })
      setVisorTarget(null)
    },
  })

  // ── Filtros y permisos ──
  const filtered = useMemo(() => {
    if (filter === 'ALL') return users
    return users.filter((u) => u.role === filter)
  }, [users, filter])

  const allowedRolesForCreate: UserRoleManaged[] = effectiveRole === 'ADMIN_L1'
    ? ['ADMIN_L2', 'DT', 'ARBITRO', 'VISOR']
    : ['DT', 'ARBITRO', 'VISOR']

  const canMutate = (target: ManagedUser): boolean => {
    if (effectiveRole === 'ADMIN_L1') return true
    if (effectiveRole === 'ADMIN_L2') return target.role !== 'ADMIN_L2'
    return false
  }

  // ── Handlers ──
  const submitCreate = (e: React.FormEvent) => {
    e.preventDefault()
    setCreateError(null)
    const payload: CreateUserPayload = {
      name: createForm.name,
      email: createForm.email,
      password: createForm.password,
      role: createForm.role,
    }
    if (createForm.role === 'ARBITRO' && createForm.licenseNumber) {
      payload.licenseNumber = createForm.licenseNumber
    }
    if (createForm.role === 'VISOR' && createForm.tournamentIds.length > 0) {
      payload.tournamentIds = createForm.tournamentIds
    }
    createMutation.mutate(payload)
  }

  const openEdit = (u: ManagedUser) => {
    setEditTarget(u)
    setEditForm({
      name: u.name,
      email: u.email,
      password: '',
      licenseNumber: u.licenseNumber ?? '',
    })
    setEditError(null)
  }

  const submitEdit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!editTarget) return
    setEditError(null)
    const payload: UpdateUserPayload = {
      name: editForm.name,
      email: editForm.email,
    }
    if (editForm.password) payload.password = editForm.password
    if (editTarget.role === 'ARBITRO' && editForm.licenseNumber) {
      payload.licenseNumber = editForm.licenseNumber
    }
    updateMutation.mutate({ id: editTarget.id, payload })
  }

  const openVisor = (u: ManagedUser) => {
    setVisorTarget(u)
    setVisorSelected(u.tournamentIds)
  }

  const toggleVisorTournament = (tId: string) => {
    setVisorSelected((prev) => prev.includes(tId) ? prev.filter((x) => x !== tId) : [...prev, tId])
  }

  const toggleCreateTournament = (tId: string) => {
    setCreateForm((prev) => ({
      ...prev,
      tournamentIds: prev.tournamentIds.includes(tId)
        ? prev.tournamentIds.filter((x) => x !== tId)
        : [...prev.tournamentIds, tId],
    }))
  }

  // ── Sin acceso ──
  if (effectiveRole === 'OTHER') {
    return (
      <div className="text-center py-12 bg-white rounded-xl shadow-sm">
        <UserCog size={48} className="mx-auto text-gray-300 mb-4" />
        <h2 className="text-lg font-semibold text-gray-700">Sin acceso</h2>
        <p className="text-sm text-gray-500 mt-1">Sólo administradores pueden gestionar usuarios.</p>
      </div>
    )
  }

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Usuarios</h1>
          <p className="text-sm text-gray-500 mt-1">
            Gestioná los administradores L2, DTs, árbitros y visores de tu organización.
          </p>
        </div>
        <button
          onClick={() => { setShowCreate(true); setCreateForm({ ...emptyCreateForm, role: allowedRolesForCreate[0] }); setCreateError(null) }}
          className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
        >
          <Plus size={20} />
          Nuevo Usuario
        </button>
      </div>

      {/* Filter chips */}
      <div className="flex gap-2 mb-4">
        {([
          ['ALL', 'Todos'],
          ['ADMIN_L2', 'L2'],
          ['DT', 'DT'],
          ['ARBITRO', 'Árbitro'],
          ['VISOR', 'Visor'],
        ] as Array<[Filter, string]>).map(([key, label]) => (
          <button
            key={key}
            onClick={() => setFilter(key)}
            className={`px-3 py-1.5 rounded-full text-sm font-medium transition-colors ${
              filter === key ? 'bg-primary-600 text-white' : 'bg-white text-gray-700 hover:bg-gray-100 border border-gray-200'
            }`}
          >
            {label}
          </button>
        ))}
      </div>

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando usuarios...</div>
      ) : filtered.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <UserCog size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay usuarios para mostrar.</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl shadow-sm overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Nombre</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Email</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Rol</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Estado</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Licencia</th>
                <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {filtered.map((u) => {
                const mutable = canMutate(u)
                return (
                  <tr key={u.id} className={u.isActive ? '' : 'bg-gray-50 opacity-60'}>
                    <td className="px-6 py-4 font-medium text-gray-900">{u.name}</td>
                    <td className="px-6 py-4 text-sm text-gray-700">{u.email}</td>
                    <td className="px-6 py-4">
                      <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${roleBadgeClass[u.role]}`}>
                        {roleLabel[u.role]}
                      </span>
                    </td>
                    <td className="px-6 py-4">
                      <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${
                        u.isActive ? 'bg-green-100 text-green-800' : 'bg-gray-200 text-gray-700'
                      }`}>
                        {u.isActive ? 'Activo' : 'Inhabilitado'}
                      </span>
                    </td>
                    <td className="px-6 py-4 text-sm text-gray-700">
                      {u.role === 'ARBITRO' ? (u.licenseNumber || <span className="text-gray-400">—</span>) : <span className="text-gray-300">—</span>}
                    </td>
                    <td className="px-6 py-4 text-right">
                      <div className="flex items-center justify-end gap-1">
                        {mutable && (
                          <button
                            onClick={() => openEdit(u)}
                            title="Editar"
                            className="p-2 text-primary-600 hover:bg-primary-50 rounded-lg transition-colors"
                          >
                            <Pencil size={16} />
                          </button>
                        )}
                        {mutable && u.role === 'VISOR' && (
                          <button
                            onClick={() => openVisor(u)}
                            title="Asignar torneos"
                            className="p-2 text-blue-600 hover:bg-blue-50 rounded-lg transition-colors"
                          >
                            <Trophy size={16} />
                          </button>
                        )}
                        {mutable && (
                          <button
                            onClick={() => toggleMutation.mutate(u.id)}
                            disabled={toggleMutation.isPending}
                            title={u.isActive ? 'Inhabilitar' : 'Habilitar'}
                            className={`p-2 rounded-lg transition-colors ${
                              u.isActive ? 'text-amber-600 hover:bg-amber-50' : 'text-green-600 hover:bg-green-50'
                            }`}
                          >
                            <Power size={16} />
                          </button>
                        )}
                        {mutable && (
                          <button
                            onClick={() => setDeleteTarget(u)}
                            title="Eliminar"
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

      {/* Create modal */}
      {showCreate && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-2xl p-6 max-h-[90vh] overflow-y-auto">
            <h2 className="text-lg font-semibold mb-4">Nuevo Usuario</h2>
            <form onSubmit={submitCreate} className="space-y-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Rol</label>
                <select
                  value={createForm.role}
                  onChange={(e) => setCreateForm({ ...createForm, role: e.target.value as UserRoleManaged })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                >
                  {allowedRolesForCreate.map((r) => (
                    <option key={r} value={r}>{roleLabel[r]}</option>
                  ))}
                </select>
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
                  <input type="text" required value={createForm.name}
                    onChange={(e) => setCreateForm({ ...createForm, name: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
                </div>
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Email</label>
                  <input type="email" required value={createForm.email}
                    onChange={(e) => setCreateForm({ ...createForm, email: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
                </div>
              </div>

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Contraseña</label>
                <input type="text" required minLength={8} value={createForm.password}
                  onChange={(e) => setCreateForm({ ...createForm, password: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none font-mono text-sm" />
                <p className="text-xs text-gray-500 mt-1">Mínimo 8 caracteres. El usuario podrá cambiarla luego.</p>
              </div>

              {createForm.role === 'ARBITRO' && (
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Número de licencia</label>
                  <input type="text" value={createForm.licenseNumber}
                    onChange={(e) => setCreateForm({ ...createForm, licenseNumber: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none font-mono text-sm"
                    placeholder="ARB-12345" />
                </div>
              )}

              {createForm.role === 'VISOR' && (
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Torneos asignados (opcional)</label>
                  {tournaments.length === 0 ? (
                    <p className="text-sm text-gray-500">No hay torneos disponibles.</p>
                  ) : (
                    <div className="flex flex-wrap gap-2">
                      {tournaments.map((t) => {
                        const selected = createForm.tournamentIds.includes(t.id)
                        return (
                          <button
                            key={t.id}
                            type="button"
                            onClick={() => toggleCreateTournament(t.id)}
                            className={`px-3 py-1.5 rounded-full text-sm border transition-colors ${
                              selected
                                ? 'bg-primary-600 text-white border-primary-600'
                                : 'bg-white text-gray-700 border-gray-300 hover:bg-gray-50'
                            }`}
                          >
                            {t.name}
                          </button>
                        )
                      })}
                    </div>
                  )}
                </div>
              )}

              {createError && (
                <div className="bg-red-50 text-red-700 p-3 rounded-lg text-sm">{createError}</div>
              )}

              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => setShowCreate(false)}
                  className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                  Cancelar
                </button>
                <button type="submit" disabled={createMutation.isPending}
                  className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                  {createMutation.isPending ? 'Creando...' : 'Crear Usuario'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Edit modal */}
      {editTarget && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-xl p-6">
            <h2 className="text-lg font-semibold mb-1">Editar Usuario</h2>
            <p className="text-sm text-gray-500 mb-4">
              Rol: <span className={`inline-flex px-2 py-0.5 text-xs font-medium rounded-full ${roleBadgeClass[editTarget.role]}`}>{roleLabel[editTarget.role]}</span>
            </p>
            <form onSubmit={submitEdit} className="space-y-4">
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
                <input type="text" required value={editForm.name}
                  onChange={(e) => setEditForm({ ...editForm, name: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Email</label>
                <input type="email" required value={editForm.email}
                  onChange={(e) => setEditForm({ ...editForm, email: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none" />
              </div>
              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Nueva contraseña (opcional)</label>
                <input type="text" value={editForm.password} minLength={editForm.password ? 8 : undefined}
                  onChange={(e) => setEditForm({ ...editForm, password: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none font-mono text-sm"
                  placeholder="Dejar vacío para no cambiar" />
              </div>
              {editTarget.role === 'ARBITRO' && (
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Número de licencia</label>
                  <input type="text" value={editForm.licenseNumber}
                    onChange={(e) => setEditForm({ ...editForm, licenseNumber: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none font-mono text-sm" />
                </div>
              )}

              {editError && (
                <div className="bg-red-50 text-red-700 p-3 rounded-lg text-sm">{editError}</div>
              )}

              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => setEditTarget(null)}
                  className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                  Cancelar
                </button>
                <button type="submit" disabled={updateMutation.isPending}
                  className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                  {updateMutation.isPending ? 'Guardando...' : 'Guardar'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Delete confirm */}
      {deleteTarget && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <div className="flex items-start gap-3 mb-4">
              <div className="bg-red-100 rounded-full p-2 flex-shrink-0">
                <AlertTriangle size={24} className="text-red-600" />
              </div>
              <div>
                <h2 className="text-lg font-semibold text-gray-900">¿Eliminar usuario?</h2>
                <p className="text-sm text-gray-500 mt-1">
                  Vas a eliminar a <strong>{deleteTarget.name}</strong> ({deleteTarget.email}).
                  Esta acción es reversible (soft delete).
                </p>
              </div>
            </div>
            <div className="flex gap-3">
              <button onClick={() => setDeleteTarget(null)}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                Cancelar
              </button>
              <button onClick={() => deleteMutation.mutate(deleteTarget.id)}
                disabled={deleteMutation.isPending}
                className="flex-1 bg-red-600 text-white py-2 rounded-lg hover:bg-red-700 disabled:opacity-50 text-sm font-medium">
                {deleteMutation.isPending ? 'Eliminando...' : 'Eliminar'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Visor tournaments modal */}
      {visorTarget && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-lg p-6 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between mb-4">
              <h2 className="text-lg font-semibold">Torneos asignados a {visorTarget.name}</h2>
              <button onClick={() => setVisorTarget(null)} className="text-gray-400 hover:text-gray-600">
                <X size={20} />
              </button>
            </div>
            {tournaments.length === 0 ? (
              <p className="text-sm text-gray-500 py-4">No hay torneos disponibles.</p>
            ) : (
              <div className="space-y-2 mb-4">
                {tournaments.map((t) => (
                  <label key={t.id} className="flex items-center gap-3 p-2 hover:bg-gray-50 rounded-lg cursor-pointer">
                    <input
                      type="checkbox"
                      checked={visorSelected.includes(t.id)}
                      onChange={() => toggleVisorTournament(t.id)}
                      className="w-4 h-4 text-primary-600 rounded"
                    />
                    <span className="text-sm text-gray-700">{t.name}</span>
                  </label>
                ))}
              </div>
            )}
            <div className="flex gap-3">
              <button onClick={() => setVisorTarget(null)}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                Cancelar
              </button>
              <button onClick={() => visorMutation.mutate({ id: visorTarget.id, ids: visorSelected })}
                disabled={visorMutation.isPending}
                className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                {visorMutation.isPending ? 'Guardando...' : 'Guardar'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
