import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'

import { organizationsApi, type OrganizationPayload } from '../services/api'
import { useAuthStore } from '../store/authStore'
import { Building2, Plus, Eye, Power, Trash2, AlertTriangle } from 'lucide-react'

interface Organization {
  id: string
  adminName: string
  email: string
  organizationName: string
  organizationSlug: string
  organizationLogoUrl: string | null
  isActive: boolean
  createdAt: string
  createdBy: string | null
}

interface FormState {
  adminName: string
  email: string
  password: string
  organizationName: string
  organizationSlug: string
  organizationLogoUrl: string
}

const emptyForm: FormState = {
  adminName: '', email: '', password: '',
  organizationName: '', organizationSlug: '', organizationLogoUrl: '',
}

export default function OrganizationsPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const startImpersonation = useAuthStore((s) => s.startImpersonation)

  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState<FormState>(emptyForm)
  const [formError, setFormError] = useState<string | null>(null)
  // Si el backend devolvió 409 con sugerencia, la guardamos para mostrar el banner
  const [slugSuggestion, setSlugSuggestion] = useState<string | null>(null)

  const [deleteTarget, setDeleteTarget] = useState<Organization | null>(null)
  const [deleteConfirmText, setDeleteConfirmText] = useState('')

  const { data, isLoading } = useQuery({
    queryKey: ['organizations'],
    queryFn: organizationsApi.getAll,
  })

  const orgs: Organization[] = data?.data?.data ?? []

  const createMutation = useMutation({
    mutationFn: (payload: OrganizationPayload) => organizationsApi.create(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['organizations'] })
      setShowForm(false)
      setForm(emptyForm)
      setFormError(null)
      setSlugSuggestion(null)
    },
    onError: (err: unknown) => {
      const ax = err as { response?: { status?: number; data?: { error?: string; data?: { suggestion?: string } } } }
      if (ax.response?.status === 409 && ax.response.data?.error === 'SLUG_TAKEN') {
        setSlugSuggestion(ax.response.data.data?.suggestion ?? null)
        setFormError(null)
      } else {
        setFormError(ax.response?.data?.error ?? 'Error al crear la organización')
      }
    },
  })

  const toggleMutation = useMutation({
    mutationFn: (id: string) => organizationsApi.toggleActive(id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['organizations'] }),
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => organizationsApi.delete(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['organizations'] })
      setDeleteTarget(null)
      setDeleteConfirmText('')
    },
  })

  const submit = (e: React.FormEvent) => {
    e.preventDefault()
    setFormError(null)
    createMutation.mutate({
      adminName: form.adminName,
      email: form.email,
      password: form.password,
      organizationName: form.organizationName,
      organizationSlug: form.organizationSlug,
      organizationLogoUrl: form.organizationLogoUrl || null,
      acceptAutoSlug: false,
    })
  }

  const acceptSuggestion = () => {
    if (!slugSuggestion) return
    createMutation.mutate({
      adminName: form.adminName,
      email: form.email,
      password: form.password,
      organizationName: form.organizationName,
      organizationSlug: form.organizationSlug,
      organizationLogoUrl: form.organizationLogoUrl || null,
      acceptAutoSlug: true,
    })
  }

  const enterAs = (org: Organization) => {
    // Limpiar todo el cache antes de cambiar de org para que no queden
    // datos de la org anterior visibles en las listas.
    queryClient.clear()
    startImpersonation(org.id, org.organizationName)
    navigate('/')
  }

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Organizaciones</h1>
          <p className="text-sm text-gray-500 mt-1">
            Gestiona los administradores L1 (dueños de cada liga/organización).
          </p>
        </div>
        <button
          onClick={() => { setShowForm(true); setForm(emptyForm); setFormError(null); setSlugSuggestion(null) }}
          className="flex items-center gap-2 bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg transition-colors"
        >
          <Plus size={20} />
          Nueva Organización
        </button>
      </div>

      {isLoading ? (
        <div className="text-center py-12 text-gray-500">Cargando organizaciones...</div>
      ) : orgs.length === 0 ? (
        <div className="text-center py-12 bg-white rounded-xl shadow-sm">
          <Building2 size={48} className="mx-auto text-gray-300 mb-4" />
          <p className="text-gray-500">No hay organizaciones. Creá la primera con el botón de arriba.</p>
        </div>
      ) : (
        <div className="bg-white rounded-xl shadow-sm overflow-hidden">
          <table className="w-full">
            <thead className="bg-gray-50 border-b border-gray-200">
              <tr>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Organización</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Admin</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Slug</th>
                <th className="text-left px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Estado</th>
                <th className="text-right px-6 py-3 text-xs font-medium text-gray-500 uppercase tracking-wider">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-200">
              {orgs.map((o) => (
                <tr key={o.id} className={o.isActive ? '' : 'bg-gray-50 opacity-60'}>
                  <td className="px-6 py-4">
                    <div className="font-medium text-gray-900">{o.organizationName}</div>
                    <div className="text-xs text-gray-500">{new Date(o.createdAt).toLocaleDateString('es-MX')}</div>
                  </td>
                  <td className="px-6 py-4">
                    <div className="text-sm text-gray-900">{o.adminName}</div>
                    <div className="text-xs text-gray-500">{o.email}</div>
                  </td>
                  <td className="px-6 py-4">
                    <code className="text-xs bg-gray-100 px-2 py-1 rounded">{o.organizationSlug}</code>
                  </td>
                  <td className="px-6 py-4">
                    <span className={`inline-flex px-2.5 py-1 text-xs font-medium rounded-full ${
                      o.isActive ? 'bg-green-100 text-green-800' : 'bg-gray-200 text-gray-700'
                    }`}>
                      {o.isActive ? 'Activa' : 'Inhabilitada'}
                    </span>
                  </td>
                  <td className="px-6 py-4 text-right">
                    <div className="flex items-center justify-end gap-1">
                      {o.isActive && (
                        <button
                          onClick={() => enterAs(o)}
                          title="Ver como esta organización"
                          className="p-2 text-primary-600 hover:bg-primary-50 rounded-lg transition-colors"
                        >
                          <Eye size={16} />
                        </button>
                      )}
                      <button
                        onClick={() => toggleMutation.mutate(o.id)}
                        disabled={toggleMutation.isPending}
                        title={o.isActive ? 'Inhabilitar' : 'Habilitar'}
                        className={`p-2 rounded-lg transition-colors ${
                          o.isActive ? 'text-amber-600 hover:bg-amber-50' : 'text-green-600 hover:bg-green-50'
                        }`}
                      >
                        <Power size={16} />
                      </button>
                      <button
                        onClick={() => { setDeleteTarget(o); setDeleteConfirmText('') }}
                        title="Eliminar permanentemente"
                        className="p-2 text-red-600 hover:bg-red-50 rounded-lg transition-colors"
                      >
                        <Trash2 size={16} />
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Create modal */}
      {showForm && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-2xl p-6 max-h-[90vh] overflow-y-auto">
            <h2 className="text-lg font-semibold mb-1">Nueva Organización</h2>
            <p className="text-sm text-gray-500 mb-4">
              Creá un nuevo ADMIN_L1. Esta persona va a poder gestionar toda su liga.
            </p>

            <form onSubmit={submit} className="space-y-4">
              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Nombre del admin</label>
                  <input type="text" required value={form.adminName}
                    onChange={(e) => setForm({ ...form, adminName: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                    placeholder="Juan Pérez" />
                </div>
                <div>
                  <label className="block text-sm font-medium text-gray-700 mb-1">Email</label>
                  <input type="email" required value={form.email}
                    onChange={(e) => setForm({ ...form, email: e.target.value })}
                    className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                    placeholder="juan@liga-norte.com" />
                </div>
              </div>

              <div>
                <label className="block text-sm font-medium text-gray-700 mb-1">Contraseña inicial</label>
                <input type="text" required minLength={8} value={form.password}
                  onChange={(e) => setForm({ ...form, password: e.target.value })}
                  className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none font-mono text-sm"
                  placeholder="MinimoOcho123!" />
                <p className="text-xs text-gray-500 mt-1">El L1 podrá cambiarla luego desde su panel.</p>
              </div>

              <div className="border-t border-gray-200 pt-4">
                <h3 className="text-sm font-semibold text-gray-700 mb-3">Datos de la organización</h3>
                <div className="space-y-4">
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Nombre</label>
                    <input type="text" required value={form.organizationName}
                      onChange={(e) => setForm({ ...form, organizationName: e.target.value })}
                      className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                      placeholder="Liga Municipal Norte" />
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Slug (identificador único)</label>
                    <input type="text" required value={form.organizationSlug}
                      onChange={(e) => { setForm({ ...form, organizationSlug: e.target.value }); setSlugSuggestion(null) }}
                      className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none font-mono text-sm"
                      placeholder="liga-norte" />
                    <p className="text-xs text-gray-500 mt-1">Solo minúsculas, números y guiones.</p>
                  </div>
                  <div>
                    <label className="block text-sm font-medium text-gray-700 mb-1">Logo URL (opcional)</label>
                    <input type="url" value={form.organizationLogoUrl}
                      onChange={(e) => setForm({ ...form, organizationLogoUrl: e.target.value })}
                      className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
                      placeholder="https://..." />
                  </div>
                </div>
              </div>

              {/* Banner de sugerencia de slug (409) */}
              {slugSuggestion && (
                <div className="bg-amber-50 border border-amber-200 rounded-lg p-4">
                  <div className="flex items-start gap-3">
                    <AlertTriangle size={20} className="text-amber-600 flex-shrink-0 mt-0.5" />
                    <div className="flex-1">
                      <p className="text-sm font-medium text-amber-900">
                        El slug <code className="bg-amber-100 px-1 rounded">{form.organizationSlug}</code> ya está en uso.
                      </p>
                      <p className="text-sm text-amber-800 mt-1">
                        Sugerimos usar: <code className="bg-amber-100 px-1.5 py-0.5 rounded font-mono">{slugSuggestion}</code>
                      </p>
                      <div className="flex gap-2 mt-3">
                        <button type="button" onClick={acceptSuggestion}
                          disabled={createMutation.isPending}
                          className="bg-amber-600 hover:bg-amber-700 text-white text-sm px-3 py-1.5 rounded-lg disabled:opacity-50">
                          Aceptar y crear con "{slugSuggestion}"
                        </button>
                        <button type="button" onClick={() => setSlugSuggestion(null)}
                          className="border border-amber-300 text-amber-900 text-sm px-3 py-1.5 rounded-lg hover:bg-amber-100">
                          Editar el slug
                        </button>
                      </div>
                    </div>
                  </div>
                </div>
              )}

              {formError && (
                <div className="bg-red-50 text-red-700 p-3 rounded-lg text-sm">{formError}</div>
              )}

              <div className="flex gap-3 pt-2">
                <button type="button" onClick={() => { setShowForm(false); setSlugSuggestion(null) }}
                  className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                  Cancelar
                </button>
                <button type="submit" disabled={createMutation.isPending || !!slugSuggestion}
                  className="flex-1 bg-primary-600 text-white py-2 rounded-lg hover:bg-primary-700 disabled:opacity-50 text-sm font-medium">
                  {createMutation.isPending ? 'Creando...' : 'Crear Organización'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Delete confirm modal — pide tipear el nombre para confirmar */}
      {deleteTarget && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded-2xl shadow-xl w-full max-w-md p-6">
            <div className="flex items-start gap-3 mb-4">
              <div className="bg-red-100 rounded-full p-2 flex-shrink-0">
                <AlertTriangle size={24} className="text-red-600" />
              </div>
              <div>
                <h2 className="text-lg font-semibold text-gray-900">Eliminar organización</h2>
                <p className="text-sm text-gray-500 mt-1">
                  Esta acción <strong>NO se puede deshacer</strong>. Se eliminarán de forma permanente:
                </p>
              </div>
            </div>
            <ul className="text-sm text-gray-700 space-y-1 mb-4 ml-12 list-disc">
              <li>El admin L1 y todos sus admins L2</li>
              <li>Todos los DTs, árbitros y visores</li>
              <li>Todos los torneos, equipos, jugadores y partidos</li>
              <li>Todas las cédulas y eventos registrados</li>
            </ul>
            <p className="text-sm text-gray-700 mb-2">
              Para confirmar, escribí <strong className="text-red-600">{deleteTarget.organizationName}</strong>:
            </p>
            <input type="text" value={deleteConfirmText}
              onChange={(e) => setDeleteConfirmText(e.target.value)}
              className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-red-500 outline-none mb-4"
              placeholder={deleteTarget.organizationName} autoFocus />
            <div className="flex gap-3">
              <button onClick={() => { setDeleteTarget(null); setDeleteConfirmText('') }}
                className="flex-1 border border-gray-300 text-gray-700 py-2 rounded-lg hover:bg-gray-50 text-sm font-medium">
                Cancelar
              </button>
              <button onClick={() => deleteMutation.mutate(deleteTarget.id)}
                disabled={deleteConfirmText !== deleteTarget.organizationName || deleteMutation.isPending}
                className="flex-1 bg-red-600 text-white py-2 rounded-lg hover:bg-red-700 disabled:opacity-30 disabled:cursor-not-allowed text-sm font-medium">
                {deleteMutation.isPending ? 'Eliminando...' : 'Eliminar permanentemente'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
