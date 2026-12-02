import { Navigate, Route, Routes } from 'react-router-dom'
import { AppShell } from './components/app-shell.jsx'
import { LoginPage } from './features/auth/login-page.jsx'
import { DashboardPage } from './features/dashboard/dashboard-page.jsx'
import { AdminOverviewPage } from './features/admin/overview-page.jsx'
import { AdminUsersPage } from './features/admin/users-page.jsx'
import { AdminCreateUserPage } from './features/admin/create-user-page.jsx'
import { AdminParcelMonitoringPage } from './features/admin/parcel-monitoring-page.jsx'
import { AdminParcelDetailsPage } from './features/admin/parcel-details-page.jsx'
import { StudentParcelDetailsPage } from './features/student/student-parcel-details-page.jsx'
import { OverviewPage } from './features/receptionist/overview-page.jsx'
import { ParcelListPage } from './features/receptionist/parcel-list-page.jsx'
import { ParcelRegisterPage } from './features/receptionist/parcel-register-page.jsx'
import { ParcelDetailsPage } from './features/receptionist/parcel-details-page.jsx'
import { PickupVerificationPage } from './features/receptionist/pickup-verification-page.jsx'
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
        <Route path="/admin" element={<ProtectedRoute allowedRole="ADMIN"><AppShell role="ADMIN" /></ProtectedRoute>}>
          <Route index element={<AdminOverviewPage />} />
          <Route path="users" element={<AdminUsersPage />} />
          <Route path="users/new" element={<AdminCreateUserPage />} />
          <Route path="parcels" element={<AdminParcelMonitoringPage />} />
          <Route path="parcels/:parcelId" element={<AdminParcelDetailsPage />} />
        </Route>
        <Route path="/student" element={<ProtectedRoute allowedRole="STUDENT"><AppShell role="STUDENT" /></ProtectedRoute>}>
          <Route index element={<DashboardPage role="STUDENT" />} />
          <Route path="parcels/:parcelId" element={<StudentParcelDetailsPage />} />
        </Route>
        <Route path="/receptionist" element={<ProtectedRoute allowedRole="RECEPTIONIST"><AppShell role="RECEPTIONIST" /></ProtectedRoute>}>
          <Route index element={<OverviewPage />} />
          <Route path="parcels" element={<ParcelListPage />} />
          <Route path="parcels/new" element={<ParcelRegisterPage />} />
          <Route path="parcels/:parcelId" element={<ParcelDetailsPage />} />
          <Route path="ready" element={<ParcelListPage status="AWAITING_PICKUP" title="Ready for pickup" />} />
          <Route path="verify" element={<PickupVerificationPage />} />
        </Route>
      </Route>
      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  )
}
