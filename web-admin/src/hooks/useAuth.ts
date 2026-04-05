import { useNavigate } from 'react-router-dom'
import { useAuthStore } from '../store/authStore'
import { authApi } from '../services/api'

export function useAuth() {
  const navigate = useNavigate()
  const { user, isAuthenticated, setAuth, logout: clearAuth } = useAuthStore()

  const login = async (email: string, password: string) => {
    const res = await authApi.login(email, password)
    const { accessToken, refreshToken, user } = res.data.data
    setAuth(accessToken, refreshToken, user)
    navigate('/')
  }

  const logout = () => {
    clearAuth()
    navigate('/login')
  }

  return { user, isAuthenticated, login, logout }
}
