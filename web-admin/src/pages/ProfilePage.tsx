import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { meApi } from '../services/api'
import { useAuthStore } from '../store/authStore'
import { UserCircle, Lock } from 'lucide-react'

const roleLabel = (role?: string): string => {
  switch (role) {
    case 'SUPER_ADMIN': return 'Super Admin'
    case 'ADMIN_L1': return 'Admin L1'
    case 'ADMIN_L2': return 'Admin L2'
    case 'DT': return 'Director Técnico'
    case 'ARBITRO': return 'Árbitro'
    case 'VISOR': return 'Visor'
    default: return role ?? '—'
  }
}

export default function ProfilePage() {
  const user = useAuthStore((s) => s.user)
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [validationError, setValidationError] = useState<string | null>(null)
  const [successMsg, setSuccessMsg] = useState<string | null>(null)

  const mutation = useMutation({
    mutationFn: ({ current, next }: { current: string; next: string }) =>
      meApi.changePassword(current, next),
    onSuccess: () => {
      setSuccessMsg('Contraseña actualizada')
      setCurrentPassword(''); setNewPassword(''); setConfirmPassword('')
      setValidationError(null)
    },
  })

  const apiError = mutation.isError
    ? ((mutation.error as any)?.response?.data?.error
        || (mutation.error as any)?.message
        || 'Error al cambiar la contraseña')
    : null

  const onSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    setSuccessMsg(null)
    if (newPassword.length < 8) {
      setValidationError('La nueva contraseña debe tener al menos 8 caracteres')
      return
    }
    if (newPassword !== confirmPassword) {
      setValidationError('Las contraseñas no coinciden')
      return
    }
    setValidationError(null)
    mutation.mutate({ current: currentPassword, next: newPassword })
  }

  return (
    <div className="max-w-2xl">
      <h1 className="text-2xl font-bold text-gray-900 mb-6">Mi perfil</h1>

      {/* User info card */}
      <div className="bg-white rounded-xl shadow-sm p-6 mb-6">
        <div className="flex items-start gap-4">
          <div className="w-14 h-14 bg-primary-100 rounded-full flex items-center justify-center flex-shrink-0">
            <UserCircle size={32} className="text-primary-600" />
          </div>
          <div className="flex-1 min-w-0">
            <h2 className="text-lg font-semibold text-gray-900">{user?.name ?? 'Usuario'}</h2>
            <p className="text-sm text-gray-500">{user?.email}</p>
            <span className="inline-block mt-2 text-xs font-medium bg-primary-50 text-primary-700 px-2 py-0.5 rounded">
              {roleLabel(user?.role)}
            </span>
          </div>
        </div>
      </div>

      {/* Change password */}
      <div className="bg-white rounded-xl shadow-sm p-6">
        <div className="flex items-center gap-2 mb-4">
          <Lock size={18} className="text-gray-700" />
          <h2 className="text-lg font-semibold text-gray-900">Cambiar contraseña</h2>
        </div>

        <form onSubmit={onSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Contraseña actual</label>
            <input
              type="password" value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)} required
              className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Nueva contraseña (mín 8)</label>
            <input
              type="password" value={newPassword} minLength={8}
              onChange={(e) => setNewPassword(e.target.value)} required
              className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-gray-700 mb-1">Confirmar nueva contraseña</label>
            <input
              type="password" value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)} required
              className="w-full px-3 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-primary-500 outline-none"
            />
          </div>

          {validationError && (
            <div className="bg-red-50 border border-red-200 rounded-lg p-3 text-sm text-red-800">{validationError}</div>
          )}
          {apiError && !validationError && (
            <div className="bg-red-50 border border-red-200 rounded-lg p-3 text-sm text-red-800">{apiError}</div>
          )}
          {successMsg && (
            <div className="bg-green-50 border border-green-200 rounded-lg p-3 text-sm text-green-800">{successMsg}</div>
          )}

          <button
            type="submit"
            disabled={mutation.isPending}
            className="bg-primary-600 hover:bg-primary-700 text-white px-4 py-2 rounded-lg disabled:opacity-50 text-sm font-medium"
          >
            {mutation.isPending ? 'Guardando...' : 'Cambiar contraseña'}
          </button>
        </form>
      </div>
    </div>
  )
}
