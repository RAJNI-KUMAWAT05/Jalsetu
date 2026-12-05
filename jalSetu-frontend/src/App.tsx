import { Link, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { useEffect, useState, type ReactNode } from 'react'
import { AppShell } from './components/AppShell'
import { DashboardPage, PortalPage } from './components/Dashboard'
import { LandingPage, AuthPage } from './components/PublicPages'
import { CleanupReviewPage, CleanupSubmissionPage, MyCleanupsPage, RewardsHistoryPage } from './components/Cleanup'
import { AdminResolutionReviewPage, OfficerInspectionDetailPage, OfficerInspectionsPage } from './components/OfficerInspections'
import InsightsDashboard from './components/InsightsDashboard'
import { authApi, getStoredUser, isLoggedIn } from './api'

function RequireAuth({ children }: { children: ReactNode }) {
  const location = useLocation()
  const [state, setState] = useState<'checking' | 'ready' | 'error'>(() => isLoggedIn() ? 'checking' : 'error')
  const [attempt, setAttempt] = useState(0)
  const hasToken = isLoggedIn()

  useEffect(() => {
    if (!hasToken) return
    let active = true
    setState('checking')
    authApi.getMe().then((response) => {
      const user = response.data?.data
      if (!user || !['CITIZEN', 'FIELD_OFFICER', 'ADMIN'].includes(user.role)) throw new Error('The account role is invalid.')
      localStorage.setItem('jalsetu_user', JSON.stringify(user))
      if (active) setState('ready')
    }).catch(() => { if (active) setState('error') })
    return () => { active = false }
  }, [hasToken, attempt])

  if (!hasToken) return <Navigate to="/login" replace state={{ from: location }} />
  if (state === 'checking') return <div className="page-content" role="status">Checking your authenticated role…</div>
  if (state === 'error') return <div className="page-content"><div className="empty-state" role="alert">Your session could not be verified. Sign in again or retry the check.<div style={{ display: 'flex', justifyContent: 'center', gap: 12, marginTop: 16 }}><Link className="button-secondary" to="/login">Sign in</Link><button className="button-primary" onClick={() => setAttempt((value) => value + 1)}>Retry</button></div></div></div>
  return <>{children}</>
}

function RequireRoleSection({ children }: { children: ReactNode }) {
  const { pathname } = useLocation()
  const section = pathname.split('/').filter(Boolean)[1] || ''
  const role = getStoredUser()?.role
  const allowed: Record<string, string[]> = {
    CITIZEN: ['map', 'report', 'reports', 'cleanup', 'cleanups', 'rewards', 'notifications', 'profile'],
    FIELD_OFFICER: ['map', 'reports', 'inspections', 'history', 'actions', 'cleanup-review', 'notifications', 'profile', 'insights'],
    ADMIN: ['map', 'report', 'reports', 'hotspots', 'water-quality', 'inspections', 'resolution-review', 'history', 'actions', 'analytics', 'users', 'cleanup-review', 'notifications', 'profile', 'insights'],
  }
  return section === '' || (role && allowed[role]?.includes(section))
    ? <>{children}</>
    : <Navigate to="/app" replace />
}

function RequireWorkflowRole({ role, children }: { role: 'ADMIN' | 'FIELD_OFFICER'; children: ReactNode }) {
  const current = getStoredUser()?.role
  if (current !== role) return <Navigate to="/app" replace />
  return <>{children}</>
}

function RoleDashboard({ role }: { role: 'CITIZEN' | 'FIELD_OFFICER' | 'ADMIN' }) {
  const userRole = getStoredUser()?.role
  const ownRole = userRole === 'FIELD_OFFICER' ? 'FIELD_OFFICER' : userRole === 'ADMIN' ? 'ADMIN' : 'CITIZEN'
  if (role !== ownRole) return <Navigate to={`/${ownRole === 'CITIZEN' ? 'community' : ownRole === 'ADMIN' ? 'authority' : 'field-officer'}/dashboard`} replace />
  return <Navigate to="/app" replace />
}

export default function App() {
  return <Routes>
    <Route path="/" element={<LandingPage />} />
    <Route path="/login" element={<AuthPage mode="login" />} />
    <Route path="/register" element={<AuthPage mode="register" />} />
    <Route path="/forgot-password" element={<AuthPage mode="forgot" />} />
    <Route path="/reset-password" element={<AuthPage mode="reset" />} />
    <Route path="/community/dashboard" element={<RequireAuth><RoleDashboard role="CITIZEN" /></RequireAuth>} />
    <Route path="/field-officer/dashboard" element={<RequireAuth><RoleDashboard role="FIELD_OFFICER" /></RequireAuth>} />
    <Route path="/authority/dashboard" element={<RequireAuth><RoleDashboard role="ADMIN" /></RequireAuth>} />
    <Route path="/app/*" element={<RequireAuth><AppShell /></RequireAuth>}>
      <Route index element={<DashboardPage />} />
      <Route path="cleanup/new" element={<RequireRoleSection><CleanupSubmissionPage /></RequireRoleSection>} />
      <Route path="cleanups" element={<RequireRoleSection><MyCleanupsPage /></RequireRoleSection>} />
      <Route path="rewards" element={<RequireRoleSection><RewardsHistoryPage /></RequireRoleSection>} />
      <Route path="cleanup-review" element={<RequireRoleSection><CleanupReviewPage /></RequireRoleSection>} />
      <Route path="inspections" element={<RequireRoleSection>{getStoredUser()?.role === 'FIELD_OFFICER' ? <OfficerInspectionsPage /> : <PortalPage />}</RequireRoleSection>} />
      <Route path="inspections/:inspectionId" element={<RequireWorkflowRole role="FIELD_OFFICER"><OfficerInspectionDetailPage /></RequireWorkflowRole>} />
      <Route path="resolution-review" element={<RequireWorkflowRole role="ADMIN"><AdminResolutionReviewPage /></RequireWorkflowRole>} />
      <Route path="insights" element={<RequireRoleSection><InsightsDashboard /></RequireRoleSection>} />
      <Route path=":section" element={<RequireRoleSection><PortalPage /></RequireRoleSection>} />
      <Route path="*" element={<Navigate to="/app" replace />} />
    </Route>
    <Route path="*" element={<Navigate to="/" replace />} />
  </Routes>
}
