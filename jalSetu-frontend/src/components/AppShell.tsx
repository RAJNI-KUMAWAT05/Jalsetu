import { useEffect, useRef, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { Activity, ArrowDownUp, Bell, CheckCircle2, ChevronDown, ChevronRight, CircleHelp, ClipboardCheck, Coins, Droplets, Gauge, Layers3, Leaf, LogOut, Map, Menu, Recycle, Search, Settings2, ShieldCheck, Sparkles, Users, Waves, X } from 'lucide-react'
import { authApi, clearAuth, getStoredUser, isLoggedIn, notificationApi } from '../api'
import { RouteErrorBoundary } from './RouteErrorBoundary'

type RoleLabel = 'Authority' | 'Citizen' | 'Field officer'
type NavItem = { label: string; path: string; icon: typeof Gauge; count?: string }

const navigation: Record<RoleLabel, NavItem[]> = {
  Authority: [
    { label: 'Overview', path: '/app', icon: Gauge },
    { label: 'Live GIS map', path: '/app/map', icon: Map },
    { label: 'Pollution reports', path: '/app/reports', icon: ClipboardCheck },
    { label: 'AI hotspots', path: '/app/hotspots', icon: Sparkles },
    { label: 'Water quality', path: '/app/water-quality', icon: Droplets },
    { label: 'Inspections', path: '/app/inspections', icon: ShieldCheck },
    { label: 'Resolution review', path: '/app/resolution-review', icon: CheckCircle2 },
    { label: 'Corrective actions', path: '/app/actions', icon: ArrowDownUp },
    { label: 'Analytics & impact', path: '/app/analytics', icon: Activity },
    { label: 'Environmental Insights', path: '/app/insights', icon: Waves },
    { label: 'User management', path: '/app/users', icon: Users },
    { label: 'Cleanup verification', path: '/app/cleanup-review', icon: ShieldCheck },
  ],
  Citizen: [
    { label: 'Overview', path: '/app', icon: Gauge },
    { label: 'Report pollution', path: '/app/report', icon: ClipboardCheck },
    { label: 'My reports', path: '/app/reports', icon: Activity },
    { label: 'Clean & Earn', path: '/app/cleanup/new', icon: Leaf },
    { label: 'My cleanups', path: '/app/cleanups', icon: Recycle },
    { label: 'Rewards history', path: '/app/rewards', icon: Coins },
    { label: 'Explore map', path: '/app/map', icon: Map },
    { label: 'Notifications', path: '/app/notifications', icon: Bell },
    { label: 'My profile', path: '/app/profile', icon: Users },
  ],
  'Field officer': [
    { label: 'Overview', path: '/app', icon: Gauge },
    { label: 'Assigned inspections', path: '/app/inspections', icon: ClipboardCheck },
    { label: 'Environmental Insights', path: '/app/insights', icon: Waves },
    { label: 'Nearby reports', path: '/app/reports', icon: Map },
    { label: 'Cleanup verification', path: '/app/cleanup-review', icon: ShieldCheck },
    { label: 'Field map', path: '/app/map', icon: Map },
    { label: 'Inspection history', path: '/app/history', icon: Activity },
    { label: 'Corrective actions', path: '/app/actions', icon: ArrowDownUp },
    { label: 'My profile', path: '/app/profile', icon: Users },
  ],
}

function mapApiRoleToLabel(apiRole?: string): RoleLabel {
  if (apiRole === 'CITIZEN') return 'Citizen'
  if (apiRole === 'FIELD_OFFICER') return 'Field officer'
  return 'Authority'
}

function initialsOf(name: string): string {
  return name.split(' ').filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('') || 'JS'
}

function notificationSeverity(type: string): 'success' | 'info' | 'warning' | 'error' {
  if (['DEADLINE_REMINDER', 'HOTSPOT_ALERT', 'WATER_QUALITY_ALERT'].includes(type)) return 'warning'
  if (['REPORT_SUBMITTED', 'REPORT_VERIFIED', 'ISSUE_RESOLVED', 'REWARD_CREDITED'].includes(type)) return 'success'
  return 'info'
}

export function AppShell() {
  const storedUser = getStoredUser()
  const [role, setRole] = useState<RoleLabel>(storedUser ? mapApiRoleToLabel(storedUser.role) : 'Authority')
  const [mobileOpen, setMobileOpen] = useState(false)
  const [searchOpen, setSearchOpen] = useState(false)
  const [searchInput, setSearchInput] = useState('')
  const [unreadCount, setUnreadCount] = useState(0)
  const [toasts, setToasts] = useState<any[]>([])
  const seenNotifications = useRef<Set<number> | null>(null)
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const section = pathname.split('/').filter(Boolean).at(-1) || 'app'
  const title = pathname === '/app/cleanup/new' ? 'Submit cleanup'
    : section === 'app' ? 'Overview' : section.replaceAll('-', ' ').replace(/\b\w/g, (c) => c.toUpperCase())

  useEffect(() => {
    if (!isLoggedIn()) return
    const refreshUnread = () => {
      notificationApi.unreadCount().then((res) => {
        setUnreadCount(res.data?.data?.unreadCount ?? 0)
      }).catch(() => {})
      notificationApi.list({ page: 0, size: 20 }).then((listRes) => {
        const notifications = listRes.data?.data?.content
        if (!Array.isArray(notifications)) return
        if (seenNotifications.current === null) {
          seenNotifications.current = new Set(notifications.map((n: any) => Number(n.id)))
          return
        }
        const fresh = notifications.filter((n: any) => !seenNotifications.current?.has(Number(n.id)))
        notifications.forEach((n: any) => seenNotifications.current?.add(Number(n.id)))
        fresh.slice(0, 3).forEach((n: any) => {
          const toast = { ...n, toastKey: `${n.id}-${Date.now()}` }
          setToasts((current) => [toast, ...current].slice(0, 4))
          if (notificationSeverity(String(n.type || '')) !== 'warning') window.setTimeout(() => setToasts((current) => current.filter((item) => item.toastKey !== toast.toastKey)), 7000)
        })
      }).catch(() => {})
    }
    refreshUnread()
    const timer = window.setInterval(() => { if (document.visibilityState === 'visible') refreshUnread() }, 60_000)
    const onVisibility = () => { if (document.visibilityState === 'visible') refreshUnread() }
    window.addEventListener('focus', refreshUnread)
    document.addEventListener('visibilitychange', onVisibility)
    return () => { window.clearInterval(timer); window.removeEventListener('focus', refreshUnread); document.removeEventListener('visibilitychange', onVisibility) }
  }, [])

  const displayName = storedUser?.fullName || 'JalSetu user'
  const displayInitials = initialsOf(displayName)

  const handleLogout = async () => {
    try {
      if (isLoggedIn()) await authApi.logout()
    } catch { /* ignore */ }
    clearAuth()
    navigate('/login')
  }

  const nav = (
    <>
      <div className="side-brand">
        <div className="brand-mark"><Waves size={21} /></div>
        <div><strong>JalSetu<span>AI</span></strong><small>LAKE INTELLIGENCE</small></div>
        <button className="mobile-close" onClick={() => setMobileOpen(false)} aria-label="Close navigation"><X size={19} /></button>
      </div>
      <div className="workspace-switch">
        <div className="workspace-icon"><Layers3 size={17} /></div>
        <div><strong>Bhopal Region</strong><small>Environmental authority</small></div>
        <ChevronDown size={15} />
      </div>
      <div className="nav-caption">WORKSPACE</div>
      <nav className="side-nav" aria-label="Main navigation">
        {navigation[role].map((item) => {
          const Icon = item.icon
          return (
            <NavLink end={item.path === '/app'} key={item.label} to={item.path} onClick={() => setMobileOpen(false)} className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
              <Icon size={17} /><span>{item.label}</span>{item.count && <i>{item.count}</i>}
            </NavLink>
          )
        })}
      </nav>
      <div className="sidebar-bottom">
        <div className="side-demo">
          <div className="demo-top"><span className="pulse-dot" />{isLoggedIn() ? 'AUTHENTICATED WORKSPACE' : 'DEMO ENVIRONMENT'}</div>
          <p>{isLoggedIn() ? 'Authenticated session active. Illustrative layers are clearly labelled.' : 'Sign in with a role-based account to access live records.'}</p>
          {role === 'Authority' && <button onClick={() => navigate('/app/analytics')}>About data <ChevronRight size={13} /></button>}
        </div>
        <button className="nav-link" onClick={() => navigate('/app/profile')}><Settings2 size={17} /><span>Settings</span></button>
        <button className="nav-link" onClick={handleLogout}><LogOut size={17} /><span>{isLoggedIn() ? 'Sign out' : 'Sign in'}</span></button>
        <div className="user-mini">
          <div className="avatar">{displayInitials}</div>
          <div><strong>{displayName}</strong><small>{role}</small></div>
          <ChevronDown size={15} />
        </div>
      </div>
    </>
  )

  return (
    <div className="app-shell">
      <aside className={`sidebar ${mobileOpen ? 'sidebar-open' : ''}`}>{nav}</aside>
      {mobileOpen && <button className="mobile-scrim" onClick={() => setMobileOpen(false)} aria-label="Close menu" />}
      <main className="main-panel">
        {toasts.length > 0 && <div className="notification-toasts" aria-live="polite" aria-label="New notifications">
          {toasts.map((toast) => <div className={`notification-toast notification-${notificationSeverity(String(toast.type || ''))}`} key={toast.toastKey}>
            <CheckCircle2 size={19} /><button className="notification-toast-content" onClick={() => { setToasts((items) => items.filter((item) => item.toastKey !== toast.toastKey)); navigate('/app/notifications') }}><strong>{toast.title}</strong><span>{toast.message}</span><small>{new Date(toast.createdAt).toLocaleString()}</small></button>
            <button className="notification-toast-dismiss" aria-label="Dismiss notification" onClick={() => setToasts((items) => items.filter((item) => item.toastKey !== toast.toastKey))}><X size={16} /></button>
          </div>)}
        </div>}
        <header className="topbar">
          <button className="mobile-menu" onClick={() => setMobileOpen(true)} aria-label="Open menu"><Menu size={20} /></button>
          <div className="breadcrumbs"><span>Workspace</span><ChevronRight size={14} /><strong>{title}</strong></div>
          <div className="top-actions">
            <div className="freshness"><span className="pulse-dot" />{role}</div>
            <button className="icon-button search-toggle" onClick={() => setSearchOpen(!searchOpen)} aria-label="Search"><Search size={18} /></button>
            <button className="icon-button notification-button" onClick={() => navigate('/app/notifications')} aria-label={`Notifications${unreadCount ? `, ${unreadCount} unread` : ''}`}>
              <Bell size={18} />{unreadCount > 0 && <i className="notification-count">{unreadCount > 99 ? '99+' : unreadCount}</i>}
            </button>
            <div className="role-wrap">
              <div className="role-button" title="Authenticated role">
                <span className="avatar avatar-small">{displayInitials}</span>
                <span>{role}</span>
              </div>
            </div>
          </div>
        </header>
        {searchOpen && (
          <div className="search-popover">
            <Search size={17} />
            <input
              autoFocus
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Search reports, locations, inspections…"
              onKeyDown={(e) => {
                if (e.key === 'Escape') setSearchOpen(false)
                if (e.key === 'Enter') {
                  setSearchOpen(false)
                  navigate(`/app/reports?q=${encodeURIComponent(searchInput.trim())}`)
                }
              }}
            />
            <kbd>ESC</kbd>
            <button onClick={() => setSearchOpen(false)} aria-label="Close search"><X size={16} /></button>
          </div>
        )}
        <RouteErrorBoundary key={pathname}><Outlet /></RouteErrorBoundary>
      </main>
    </div>
  )
}
