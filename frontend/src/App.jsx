import { Navigate, Route, Routes } from 'react-router-dom'
import { AppShell } from './components/app-shell.jsx'
import { LoginPage } from './features/auth/login-page.jsx'
import { DashboardPage } from './features/dashboard/dashboard-page.jsx'
import { ProtectedRoute } from './routes/protected-route.jsx'
import { roleHome } from './routes/roles.js'
import { useAuthStore } from './store/auth-store.js'

function HomeRedirect() {
  const user = useAuthStore((state) => state.user)
  return <Navigate to={user ? roleHome[user.role] : '/login'} replace />
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/" element={<HomeRedirect />} />
        {Object.entries(roleHome).map(([role, path]) => (
          <Route
            key={role}
            path={`${path}/*`}
            element={
              <ProtectedRoute allowedRole={role}>
                <AppShell role={role} />
              </ProtectedRoute>
            }
          >
            <Route index element={<DashboardPage role={role} />} />
          </Route>
        ))}
      </Route>
      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  )
}
