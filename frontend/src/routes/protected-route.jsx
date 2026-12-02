import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { roleHome } from './roles.js'
import { useAuthStore } from '../store/auth-store.js'

export function ProtectedRoute({ allowedRole, children }) {
  const token = useAuthStore((state) => state.accessToken)
  const expiresAt = useAuthStore((state) => state.expiresAt)
  const user = useAuthStore((state) => state.user)
  const logout = useAuthStore((state) => state.logout)
  const location = useLocation()

  if (!token || !expiresAt || expiresAt <= Date.now()) {
    if (token) logout()
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  if (allowedRole && user?.role !== allowedRole) {
    return <Navigate to={roleHome[user?.role] || '/login'} replace />
  }

  return children || <Outlet />
}
