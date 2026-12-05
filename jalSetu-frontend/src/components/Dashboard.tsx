import { lazy, Suspense, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { Activity, ArrowRight, ArrowUpRight, CalendarDays, Check, ChevronDown, ChevronRight, ClipboardCheck, Clock3, Droplets, Filter, Layers3, MapPin, MoreHorizontal, Plus, Search, SlidersHorizontal, Sparkles, TrendingUp, Waves, X } from 'lucide-react'
import { actionApi, API_BASE_URL, apiErrorMessage, dashboardApi, getStoredUser, hotspotApi, inspectionApi, isLoggedIn, notificationApi, reportApi, reportResolutionApi, userApi, waterBodyApi, waterQualityApi } from '../api'
import { CleanEarnCard, CleanupReviewSummary } from './Cleanup'
import { MediaCapture } from './MediaCapture'
import { ProtectedEvidenceStrip } from './ProtectedEvidenceStrip'
import { useBackendRefresh } from '../api/useBackendRefresh'

const colors = ['lavender', 'peach', 'mint', 'sky', 'rose']
const MiniMap = lazy(() => import('./MapViews').then((module) => ({ default: module.MiniMap })))
const LocationPicker = lazy(() => import('./MapViews').then((module) => ({ default: module.LocationPicker })))
const LocationPreview = lazy(() => import('./MapViews').then((module) => ({ default: module.LocationPreview })))
const SpeechDescription = lazy(() => import('./SpeechDescription').then((module) => ({ default: module.SpeechDescription })))
const ActivityChart = lazy(() => import('./ChartViews').then((module) => ({ default: module.ActivityChart })))
const CategoryChart = lazy(() => import('./ChartViews').then((module) => ({ default: module.CategoryChart })))
const WaterQualityChart = lazy(() => import('./ChartViews').then((module) => ({ default: module.WaterQualityChart })))
const AnalyticsChart = lazy(() => import('./ChartViews').then((module) => ({ default: module.AnalyticsChart })))

function formatEnum(val: string) {
  return val.replaceAll('_', ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())
}

function Status({ children }: { children: string }) {
  const c = children.toLowerCase()
  return (
    <span className={`status-pill ${c.includes('pending') || c.includes('submitted') ? 'status-amber' : c.includes('assigned') ? 'status-blue' : c.includes('progress') ? 'status-violet' : c.includes('verified') || c.includes('approved') ? 'status-green' : c.includes('resolved') || c.includes('completed') ? 'status-slate' : 'status-green'}`}>
      <i />{children}
    </span>
  )
}

function SectionTitle({ eyebrow, title, description, action }: { eyebrow: string; title: string; description?: string; action?: ReactNode }) {
  return (
    <div className="section-title">
      <div><div className="eyebrow">{eyebrow}</div><h2>{title}</h2>{description && <p>{description}</p>}</div>
      {action}
    </div>
  )
}

function AuthorityDashboard() {
  const refreshKey = useBackendRefresh()
  const [period, setPeriod] = useState('Last 7 days')
  const [toast, setToast] = useState(false)
  const [query, setQuery] = useState('')
  const [overview, setOverview] = useState<Record<string, any> | null>(null)
  const [overviewError, setOverviewError] = useState('')
  const [trendSeries, setTrendSeries] = useState<any[] | null>(null)
  const [hotspots, setHotspots] = useState<any[]>([])
  const [hotspotsError, setHotspotsError] = useState('')
  const [recentReportRecords, setRecentReportRecords] = useState<any[]>([])
  const [recentReportsError, setRecentReportsError] = useState('')
  const [latestReading, setLatestReading] = useState<any | null>(null)
  const [qualityError, setQualityError] = useState('')
  const [trendError, setTrendError] = useState('')
  const storedUser = getStoredUser()

  useEffect(() => {
    dashboardApi.overview().then((res) => setOverview(res.data?.data ?? null)).catch((error) => setOverviewError(apiErrorMessage(error, 'Unable to load dashboard data.')))
    reportApi.list({ size: 10 }).then((res) => setRecentReportRecords(res.data?.data?.content ?? []))
      .catch((error) => { setRecentReportRecords([]); setRecentReportsError(apiErrorMessage(error, 'Unable to load recent reports.')) })
    hotspotApi.list().then((res) => { setHotspots(res.data?.data ?? []); setHotspotsError('') })
      .catch((error) => setHotspotsError(apiErrorMessage(error, 'Unable to load priority hotspots.')))
    waterQualityApi.latest().then((res) => { setLatestReading(res.data?.data ?? null); setQualityError('') })
      .catch((error) => {
        if (error?.response?.status === 404) { setLatestReading(null); setQualityError('') }
        else setQualityError(apiErrorMessage(error, 'Unable to load the latest water-quality reading.'))
      })
  }, [refreshKey])

  useEffect(() => {
    const days = period === 'Last 30 days' ? 30 : 7
    dashboardApi.trends(days).then((res) => {
      if (Array.isArray(res.data?.data)) { setTrendSeries(res.data.data); setTrendError('') }
    }).catch((error) => { setTrendSeries([]); setTrendError(apiErrorMessage(error, 'Unable to load dashboard trends.')) })
  }, [period])

  const reportRows = useMemo(() => {
    if (recentReportRecords.length) {
      return recentReportRecords.map((r: any, idx: number) => ({
        id: r.reportCode,
        type: formatEnum(r.category),
        location: r.locationText,
        date: new Date(r.createdAt).toLocaleDateString('en-IN', { day: '2-digit', month: 'short' }),
        status: formatEnum(r.status),
        priority: formatEnum(r.severity),
        illustrative: r.isIllustrative,
        initials: r.reportCode.slice(-2),
        color: colors[idx % colors.length],
      }))
    }
    return []
  }, [recentReportRecords])

  const filtered = useMemo(
    () => reportRows.filter((r: any) => `${r.id} ${r.type} ${r.location} ${r.status}`.toLowerCase().includes(query.toLowerCase())),
    [reportRows, query]
  )

  const categoryData = useMemo(() => {
    if (overview?.reportsByCategory) {
      const bc = overview.reportsByCategory
      const total = Object.values(bc).reduce((a: number, b: any) => a + Number(b), 0)
      if (!total) return []
      const palette = ['#16866d', '#65b6a2', '#b1d8ca', '#e5ece8', '#3878a4', '#db8a56', '#899b8e']
      return Object.entries(bc).filter(([, count]) => Number(count) > 0).map(([categoryName, count], index) => ({
        name: formatEnum(categoryName), value: Math.round((Number(count) * 100) / total), color: palette[index % palette.length],
      }))
    }
    return []
  }, [overview])

  const kpiCards = [
    { label: 'Monitored waterbodies', value: overview ? String(overview.totalWaterBodies).padStart(2, '0') : '—', delta: 'Across Bhopal region', icon: Waves, tint: 'mint' },
    { label: 'Pollution reports', value: overview ? String(overview.totalReports) : '—', delta: 'Database records', icon: Activity, tint: 'blue', up: true },
    { label: 'Pending verification', value: overview ? String(overview.pendingReports) : '—', delta: 'Awaiting review', icon: Clock3, tint: 'amber' },
    { label: 'Priority hotspots', value: overview ? String(overview.highPriorityHotspots).padStart(2, '0') : '—', delta: 'Calculated risk priority · not confirmed', icon: Sparkles, tint: 'purple' },
    { label: 'Active inspections', value: overview ? String(overview.activeInspections).padStart(2, '0') : '—', delta: 'Officers in field', icon: MapPin, tint: 'mint' },
    { label: 'Issues resolved', value: overview ? String(overview.resolvedReports) : '—', delta: 'Verified closures', icon: Check, tint: 'mint', up: true },
    { label: 'Cleanup reviews', value: overview ? String(overview.pendingCleanupContributions ?? 0) : '-', delta: 'Awaiting field verification', icon: ClipboardCheck, tint: 'amber' },
    { label: 'Reward credits', value: overview ? Number(overview.rewardCreditsAwarded ?? 0).toLocaleString() : '-', delta: 'Issued after approval', icon: Sparkles, tint: 'mint' },  ]

  const readingRows = useMemo(() => {
    if (latestReading?.measurements?.length) {
      return latestReading.measurements.slice(0, 3).map((m: any) => ({
        name: formatEnum(m.parameter),
        value: String(m.value),
        unit: m.unit,
        state: formatEnum(m.status),
        fill: Math.min(100, Math.max(20, Math.round(m.value * 10))),
      }))
    }
    return []
  }, [latestReading])

  const weeklyData = useMemo(() => {
    if (Array.isArray(trendSeries) && trendSeries.length > 0) {
      return trendSeries
    }
    if (Array.isArray(overview?.weeklyTrends) && overview.weeklyTrends.length > 0) {
      return overview.weeklyTrends
    }
    return []
  }, [trendSeries, overview])

  return (
    <div className="page-content">
      <div className="welcome-row">
        <div>
          <div className="eyebrow">BHOPAL MONITORING PLATFORM <span className="demo-tag">{overview ? 'LIVE DATABASE' : overviewError ? 'DATA UNAVAILABLE' : 'LOADING DATA'}</span></div>
          <h1>Good day, {storedUser?.fullName?.split(' ')[0] || 'there'} <span className="wave-hand">✳</span></h1>
          <p>Here&apos;s what&apos;s happening across Bhopal&apos;s waterbodies today.</p>
        </div>
        <div className="welcome-actions">
          <button className="button-secondary" onClick={() => setPeriod(period === 'Last 7 days' ? 'Last 30 days' : 'Last 7 days')}>
            <CalendarDays size={16} />{period}<ChevronDown size={14} />
          </button>
          <Link className="button-primary" to="/app/report"><Plus size={17} />New report</Link>
        </div>
      </div>

      {overviewError && <div className="empty-state" role="alert">{overviewError}</div>}

      <div className="demo-banner">
        <span className="banner-icon"><Activity size={16} /></span>
        <span><strong>Transparency notice</strong> · Citizen reports and AI priority scores are triage signals, not official environmental determinations unless verified by lab sampling.</span>
        <button onClick={() => setToast(true)} aria-label="Dismiss notice">×</button>
      </div>

      <div className="kpi-grid">
        {kpiCards.map((k) => {
          const Icon = k.icon
          return (
            <article key={k.label} className="kpi-card">
              <div className="kpi-top"><span>{k.label}</span><span className={`kpi-icon ${k.tint}`}><Icon size={17} /></span></div>
              <div className="kpi-value">{k.value}</div>
              <div className="kpi-foot">{k.up ? <ArrowUpRight size={14} /> : null}<span>{k.delta}</span></div>
            </article>
          )
        })}
      </div>

      <div className="dashboard-grid charts-row">
        <section className="surface chart-card">
          <div className="card-head"><div><h3>Reports &amp; inspections</h3><p>Daily activity across the Bhopal region</p></div></div>
          <div className="chart-legend"><span><i className="legend-dot green" />Pollution reports</span><span><i className="legend-dot pale" />Inspections</span></div>
          {trendError && <div className="empty-state" role="alert">{trendError}</div>}
          <div className="chart-area">
            <Suspense fallback={<div className="empty-state" role="status">Loading chart…</div>}><ActivityChart data={weeklyData} /></Suspense>
          </div>
        </section>

        <section className="surface category-card">
          <div className="card-head"><div><h3>Reports by category</h3><p>{overview ? overview.totalReports : '—'} submitted reports</p></div></div>
          <div className="donut-wrap">
            <Suspense fallback={<div className="empty-state" role="status">Loading chart…</div>}><CategoryChart data={categoryData} /></Suspense>
            <div className="donut-center"><strong>{overview ? overview.totalReports : '—'}</strong><span>reports</span></div>
          </div>
          <div className="category-legend">{categoryData.map((c) => <div key={c.name}><span><i style={{ background: c.color }} />{c.name}</span><strong>{c.value}%</strong></div>)}</div>
        </section>
      </div>

      <div className="dashboard-grid lower-row">
        <section className="surface reports-card">
          <div className="card-head"><div><h3>Recent pollution reports</h3><p>Latest community reports across the region</p></div><Link className="text-link" to="/app/reports">View all <ArrowRight size={14} /></Link></div>
          <div className="table-tools">
            <label className="table-search"><Search size={15} /><input value={query} onChange={(e) => setQuery(e.target.value)} placeholder="Search reports…" /></label>
            <Link className="filter-button" to="/app/reports"><Filter size={15} />Open report filters</Link>
          </div>
          <div className="table-scroll">
            <table>
              <thead><tr><th>REPORT</th><th>LOCATION</th><th>STATUS</th><th>PRIORITY</th><th></th></tr></thead>
              <tbody>
                {filtered.map((r: any) => (
                  <tr key={r.id}>
                    <td><div className="report-cell"><span className={`report-avatar ${r.color}`}>{r.initials}</span><div><strong>{r.type}</strong><small>{r.id} · {r.date}{r.illustrative ? ' · Illustrative demo' : ''}</small></div></div></td>
                    <td className="location-cell">{r.location}</td>
                    <td><Status>{r.status}</Status></td>
                    <td><span className={`priority priority-${r.priority.toLowerCase()}`}><i />{r.priority}</span></td>
                    <td><Link to={`/app/reports?q=${encodeURIComponent(r.id)}`} className="more-button row-more" aria-label={`Open ${r.id}`}><MoreHorizontal size={18} /></Link></td>
                  </tr>
                ))}
              </tbody>
            </table>
            {filtered.length === 0 && <div className="empty-state">{recentReportsError || (query ? 'No reports match the current search.' : 'No reports to display.')}</div>}
          </div>
          <div className="table-footer">
            <span>Showing {filtered.length} recent reports</span>
            <Link className="text-link" to="/app/reports">Open full queue <ArrowRight size={14} /></Link>
          </div>
        </section>

        <section className="surface hotspot-card">
          <div className="card-head"><div><h3>Priority hotspots</h3><p>AI-assisted inspection queue</p></div><Link className="icon-more-link" to="/app/hotspots"><ArrowRight size={16} /></Link></div>
          <div className="ai-note"><Sparkles size={14} /><span>Priority signals only — not confirmed pollution</span></div>
          {hotspots.slice(0, 3).map((h: any, i: number) => (
            <div className="hotspot-row" key={h.hotspotCode}>
              <div className={`hotspot-rank rank-${i + 1}`}>{String(i + 1).padStart(2, '0')}</div>
              <div className="hotspot-info"><strong>{h.name}</strong><small>{h.hotspotCode} <span>·</span> {h.reportCount} reports</small></div>
              <div className="hotspot-score"><strong>{h.priorityScore}</strong><small>{formatEnum(h.riskCategory)}</small></div>
            </div>
          ))}
          {hotspotsError ? <div className="empty-state" role="alert">{hotspotsError}</div> : hotspots.length === 0 && <div className="empty-state">No operational hotspots have sufficient evidence yet.</div>}
          <Link to="/app/hotspots" className="button-soft full-button">Explore hotspot intelligence <ArrowRight size={14} /></Link>
        </section>
      </div>

      <div className="dashboard-grid bottom-row">
        <section className="surface map-card">
          <div className="card-head"><div><h3>Regional overview</h3><p>Monitoring activity around Bhopal</p></div><Link className="text-link" to="/app/map">Open live map <ArrowRight size={14} /></Link></div>
          <Suspense fallback={<div className="empty-state" role="status">Loading interactive map…</div>}><MiniMap /></Suspense>
        </section>
        <section className="surface quality-card">
          <div className="card-head"><div><h3>Water quality snapshot</h3><p>{qualityError || (latestReading ? latestReading.samplingLocation : 'No reading available')}</p></div><Link className="icon-more-link" to="/app/water-quality"><ArrowRight size={16} /></Link></div>
          <div className="readings-list">
            {readingRows.map((r: any) => (
              <div className="reading-row" key={r.name}>
                <div className="reading-name"><Droplets size={15} /><span>{r.name}</span></div>
                <div className="reading-meter"><i style={{ width: `${r.fill}%` }} /></div>
                <div className="reading-value"><strong>{r.value}</strong><small>{r.unit}</small></div>
                <span className={`reading-state ${r.state === 'Monitor' ? 'monitor' : ''}`}>{r.state}</span>
              </div>
            ))}
          </div>
          <div className="quality-foot">
          <span>{latestReading ? `${latestReading.provenance?.replaceAll('_', ' ') ?? 'UNKNOWN SOURCE'}${latestReading.isVerified ? ' · REVIEWED' : ' · UNREVIEWED'}` : 'NO SAMPLE'}</span>
            <span>{latestReading ? new Date(latestReading.sampledAt).toLocaleDateString('en-IN') : '—'} <ChevronRight size={13} /></span>
          </div>
        </section>
      </div>

      {toast && <div className="toast-message" role="status"><Check size={16} />Notice dismissed<button onClick={() => setToast(false)} aria-label="Close">×</button></div>}
    </div>
  )
}

const categoryToEnum: Record<string, string> = {
  'Sewage discharge': 'SEWAGE_DISCHARGE',
  'Garbage dumping': 'GARBAGE_DUMPING',
  'Water discoloration': 'WATER_DISCOLORATION',
  'Unusual odour': 'UNUSUAL_ODOUR',
  Other: 'OTHER',
}

function PersonalDashboard({ role }: { role: 'CITIZEN' | 'FIELD_OFFICER' }) {
  const refreshKey = useBackendRefresh()
  const requestVersion = useRef(0)
  const [reports, setReports] = useState<any[]>([])
  const [inspections, setInspections] = useState<any[]>([])
  const [actions, setActions] = useState<any[]>([])
  const [unread, setUnread] = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [personalAnalytics, setPersonalAnalytics] = useState<any>(null)

  useEffect(() => {
    const version = ++requestVersion.current
    const requests = role === 'CITIZEN'
      ? [reportApi.list({ size: 100 }), notificationApi.unreadCount(), dashboardApi.citizen()]
      : [inspectionApi.list({ size: 100 }), actionApi.list({ size: 100 }), notificationApi.unreadCount(), dashboardApi.officer()]
    Promise.all(requests).then((responses: any[]) => {
      if (version !== requestVersion.current) return
      if (role === 'CITIZEN') {
        setReports(responses[0].data?.data?.content ?? [])
        setUnread(responses[1].data?.data?.unreadCount ?? 0)
        setPersonalAnalytics(responses[2].data?.data ?? null)
      } else {
        setInspections(responses[0].data?.data?.content ?? [])
        setActions(responses[1].data?.data?.content ?? [])
        setUnread(responses[2].data?.data?.unreadCount ?? 0)
        setPersonalAnalytics(responses[3].data?.data ?? null)
      }
    }).catch((err) => { if (version === requestVersion.current) setError(apiErrorMessage(err, 'Unable to load your assigned work.')) })
      .finally(() => { if (version === requestVersion.current) setLoading(false) })
  }, [role, refreshKey])

  const citizenCounts = {
    pending: Number(personalAnalytics?.reportsByStatus?.SUBMITTED || 0) + Number(personalAnalytics?.reportsByStatus?.PENDING_REVIEW || 0),
    investigating: Number(personalAnalytics?.reportsByStatus?.VERIFIED || 0) + Number(personalAnalytics?.reportsByStatus?.INSPECTION_ASSIGNED || 0) + Number(personalAnalytics?.reportsByStatus?.ACTION_IN_PROGRESS || 0),
    resolved: Number(personalAnalytics?.resolvedReports || 0),
  }
  const officerInspections = personalAnalytics?.inspectionsByStatus || {}
  const officerActions = personalAnalytics?.actionsByStatus || {}
  const officerInspectionTotal = Object.values(officerInspections).reduce((sum: number, count: any) => sum + Number(count), 0)
  const officerCounts = {
    assigned: Number(officerInspections.ASSIGNED || 0) + Number(officerInspections.INFO_REQUESTED || 0),
    active: Number(officerInspections.IN_PROGRESS || 0),
    actions: ['PENDING','IN_PROGRESS','INFO_REQUESTED','REJECTED'].reduce((sum, status) => sum + Number(officerActions[status] || 0), 0),
  }
  const cards = role === 'CITIZEN'
    ? [['My reports', Number(personalAnalytics?.totalReports || 0), Activity], ['Awaiting review', citizenCounts.pending, Clock3], ['Under investigation', citizenCounts.investigating, MapPin], ['Resolved', citizenCounts.resolved, Check]]
    : [['Assigned reports', Number(personalAnalytics?.assignedReports || 0), MapPin], ['Assigned inspections', officerInspectionTotal, ClipboardCheck], ['Cleanup reviews', Number(personalAnalytics?.pendingCleanupReviews || 0), Clock3], ['In progress', officerCounts.active, Activity], ['Completed tasks', Number(personalAnalytics?.completedInspections || 0) + Number(personalAnalytics?.completedActions || 0), Check], ['Overdue work', Number(personalAnalytics?.overdueInspections || 0) + Number(personalAnalytics?.overdueActions || 0), Clock3]]
  return <div className="page-content">
    <div className="welcome-row"><div><div className="eyebrow">{role === 'CITIZEN' ? 'CITIZEN PORTAL' : 'FIELD OPERATIONS'}</div>
      <h1>{role === 'CITIZEN' ? 'Your lake reports' : 'Your assigned work'}</h1>
      <p>{role === 'CITIZEN' ? 'Track the progress of reports you submitted.' : 'Inspections and corrective actions assigned to your account.'}</p>
    </div><div className="welcome-actions"><Link className="button-secondary" to="/app/notifications">Notifications {unread > 0 ? `(${unread})` : ''}</Link>
      {role === 'CITIZEN' && <Link className="button-primary" to="/app/report"><Plus size={16} />New report</Link>}
    </div></div>
    {error && <div className="empty-state" role="alert">{error}</div>}
    <div className="kpi-grid">{cards.map(([label, value, Icon]: any) => <article className="kpi-card" key={label}><div className="kpi-top"><span>{label}</span><span className="kpi-icon mint"><Icon size={17} /></span></div><div className="kpi-value">{loading ? '—' : value}</div></article>)}</div>
    {role === 'CITIZEN' ? <CleanEarnCard /> : <CleanupReviewSummary />}
    <section className="surface reports-card"><div className="card-head"><div><h3>{role === 'CITIZEN' ? 'Recent reports' : 'My Assigned Inspections'}</h3><p>Live records associated with your account</p></div>
      <Link className="text-link" to={role === 'CITIZEN' ? '/app/reports' : '/app/inspections'}>Open queue <ArrowRight size={14} /></Link></div>
      {loading ? <div className="empty-state" role="status">Loading your records…</div> : role === 'CITIZEN'
        ? reports.length ? <div className="table-scroll"><table><thead><tr><th>REPORT</th><th>LOCATION</th><th>STATUS</th><th>UPDATED</th></tr></thead><tbody>{reports.slice(0, 8).map((r) => <tr key={r.id}><td>{r.reportCode}</td><td>{r.locationText}</td><td><Status>{formatEnum(r.status)}</Status></td><td>{new Date(r.updatedAt).toLocaleDateString('en-IN')}</td></tr>)}</tbody></table></div> : <div className="empty-state">You have not submitted any reports yet.</div>
        : inspections.length ? <div className="table-scroll"><table><thead><tr><th>INSPECTION</th><th>REPORT</th><th>LOCATION</th><th>INSPECTION STATUS</th><th>REPORT STATUS</th><th>ASSIGNED</th><th>ACTION</th></tr></thead><tbody>{inspections.slice(0, 8).map((i) => <tr key={i.id}><td>{i.inspectionCode} · #{i.id}</td><td>{i.reportId != null ? `${i.reportCode || 'Linked report'} · #${i.reportId}` : 'No linked report'}</td><td>{i.reportLocationText || i.waterBodyName || 'Field location'}</td><td><Status>{formatEnum(i.status)}</Status></td><td>{i.reportStatus ? <Status>{formatEnum(i.reportStatus)}</Status> : i.reportId != null ? 'Status unavailable' : '—'}</td><td>{new Date(i.assignmentDate || i.createdAt).toLocaleDateString('en-IN')}</td><td><Link className="button-secondary report-view-action" to={role === 'FIELD_OFFICER' ? `/app/inspections/${i.id}` : `/app/inspections?inspectionId=${i.id}`}>Open inspection <ArrowRight size={14} /></Link></td></tr>)}</tbody></table></div> : <div className="empty-state">No inspections are assigned to you.</div>}
    </section>
    <section className="surface map-card wide-map-card"><div className="card-head"><div><h3>Public lake monitoring map</h3><p>Reported locations and monitoring layers</p></div><Link to="/app/map" className="text-link">Open map <ArrowRight size={14} /></Link></div><Suspense fallback={<div className="empty-state" role="status">Loading interactive map…</div>}><MiniMap /></Suspense></section>
  </div>
}

export function DashboardPage() {
  const role = getStoredUser()?.role
  if (role === 'CITIZEN' || role === 'FIELD_OFFICER') return <PersonalDashboard role={role} />
  return <AuthorityDashboard />
}

export function PortalPage() {
  const refreshKey = useBackendRefresh()
  const { pathname, search } = useLocation()
  const navigate = useNavigate()
  const slug = pathname.split('/').at(-1) || ''
  const title = slug.replaceAll('-', ' ').replace(/\b\w/g, (c) => c.toUpperCase())
  const [saved, setSaved] = useState(false)
  const [toastMsg, setToastMsg] = useState('')
  const [filter, setFilter] = useState('All priorities')
  const [layerTypeFilter, setLayerTypeFilter] = useState('All')
  const [mapQuery, setMapQuery] = useState('')
  const [mapCategory, setMapCategory] = useState('')
  const [mapSeverity, setMapSeverity] = useState('')
  const [mapStatus, setMapStatus] = useState('')
  const [mapFromDate, setMapFromDate] = useState('')
  const [mapToDate, setMapToDate] = useState('')
  const storedUser = getStoredUser()
  const userRole = storedUser?.role || ''
  const isAdmin = userRole === 'ADMIN'
  const isStaff = userRole === 'ADMIN' || userRole === 'FIELD_OFFICER'

  // Report form state
  const [category, setCategory] = useState('')
  const [severity, setSeverity] = useState('MEDIUM')
  const [locationText, setLocationText] = useState('')
  const geocodedReportAddress = useRef('')
  const [description, setDescription] = useState('')
  const [lat, setLat] = useState<number | null>(null)
  const [lng, setLng] = useState<number | null>(null)
  const [reportLocationConfirmed, setReportLocationConfirmed] = useState(false)
  const [reportNearbyRadius, setReportNearbyRadius] = useState(3)
  const [waterBodyId, setWaterBodyId] = useState<string>('')
  const [reportMedia, setReportMedia] = useState<File[]>([])
  const [submitting, setSubmitting] = useState(false)
  const [reportUploadProgress, setReportUploadProgress] = useState<number | null>(null)
  const [waterBodies, setWaterBodies] = useState<any[]>([])

  // Dynamic data states
  const [reportsList, setReportsList] = useState<any[]>([])
  const [reportsPage, setReportsPage] = useState(0)
  const [reportsTotalPages, setReportsTotalPages] = useState(0)
  const [reportsTotalElements, setReportsTotalElements] = useState(0)
  const [reportsLoading, setReportsLoading] = useState(false)
  const [reportsError, setReportsError] = useState('')
  const [reportHistoryLoading, setReportHistoryLoading] = useState(false)
  const [reportHistoryError, setReportHistoryError] = useState('')
  const [reportStatusFilter, setReportStatusFilter] = useState('')
  const [reportCategoryFilter, setReportCategoryFilter] = useState('')
  const [reportSeverityFilter, setReportSeverityFilter] = useState('')
  const [reportFromDate, setReportFromDate] = useState('')
  const [reportToDate, setReportToDate] = useState('')
  const [reportSearchInput, setReportSearchInput] = useState('')
  const [reportSearch, setReportSearch] = useState('')
  const [reportSort, setReportSort] = useState('newest')
  const [reportSummary, setReportSummary] = useState<Record<string, number> | null>(null)
  const [reportSummaryLoading, setReportSummaryLoading] = useState(false)
  const [reportSummaryError, setReportSummaryError] = useState('')
  const [reportSummaryRetry, setReportSummaryRetry] = useState(0)
  const [reportsRetry, setReportsRetry] = useState(0)
  const [reportActionPending, setReportActionPending] = useState(false)
  const [reportRelatedInspections, setReportRelatedInspections] = useState<any[]>([])
  const [reportRelatedActions, setReportRelatedActions] = useState<any[]>([])
  const [hotspotsList, setHotspotsList] = useState<any[]>([])
  const [hotspotStats, setHotspotStats] = useState<any>(null)
  const [readingsList, setReadingsList] = useState<any[]>([])
  const [waterQualitySources, setWaterQualitySources] = useState<any[]>([])
  const [wqDataSourceId, setWqDataSourceId] = useState('')
  const [inspectionsList, setInspectionsList] = useState<any[]>([])
  const [actionsList, setActionsList] = useState<any[]>([])
  const [notificationsList, setNotificationsList] = useState<any[]>([])
  const [queueLoading, setQueueLoading] = useState(false)
  const [queueError, setQueueError] = useState('')
  const [usersList, setUsersList] = useState<any[]>([])
  const [usersLoading, setUsersLoading] = useState(false)
  const [usersError, setUsersError] = useState('')
  const [usersPage, setUsersPage] = useState(0)
  const [usersTotal, setUsersTotal] = useState(0)
  const [usersRoleFilter, setUsersRoleFilter] = useState('')
  const [usersSearch, setUsersSearch] = useState('')
  const [usersSearchInput, setUsersSearchInput] = useState('')
  const [usersRetry, setUsersRetry] = useState(0)
  const [officersList, setOfficersList] = useState<any[]>([])
  const [analyticsData, setAnalyticsData] = useState<Record<string, any> | null>(null)
  const [profileName, setProfileName] = useState('')
  const [profilePhone, setProfilePhone] = useState('')
  const [profileEmail, setProfileEmail] = useState('')
  const [profileRole, setProfileRole] = useState('')

  // Interactive detail & creation states
  const [selectedReport, setSelectedReport] = useState<any | null>(null)
  const [reportHistory, setReportHistory] = useState<any[]>([])
  const [statusRemarks, setStatusRemarks] = useState('')
  const [rejectionReason, setRejectionReason] = useState('')
  const [assignOfficerId, setAssignOfficerId] = useState('')

  const [selectedInspection, setSelectedInspection] = useState<any | null>(null)
  const selectedInspectionPanel = useRef<HTMLElement | null>(null)
  const lastUrlInspectionId = useRef('')
  const [inspectionSaving, setInspectionSaving] = useState(false)
  const [inspectionSaveError, setInspectionSaveError] = useState('')
  const [inspectionActions, setInspectionActions] = useState<any[]>([])
  const [inspObservedSeverity, setInspObservedSeverity] = useState('')
  const [inspAdditionalObservations, setInspAdditionalObservations] = useState('')
  const [inspInspectionAt, setInspInspectionAt] = useState('')
  const [inspActionRequired, setInspActionRequired] = useState('')
  const [inspResolutionJustification, setInspResolutionJustification] = useState('')
  const [resolutionSummary, setResolutionSummary] = useState('')
  const [resolutionReviewNotes, setResolutionReviewNotes] = useState('')
  const [inspectionFilter, setInspectionFilter] = useState('ALL')
  const [inspectionPage, setInspectionPage] = useState(0)
  const [inspectionTotalPages, setInspectionTotalPages] = useState(1)
  const [resolutionPending, setResolutionPending] = useState(false)
  const [inspectionLatitude, setInspectionLatitude] = useState<number | null>(null)
  const [inspectionLongitude, setInspectionLongitude] = useState<number | null>(null)
  const [inspectionLocationChanged, setInspectionLocationChanged] = useState(false)
  const [inspectionLocationConfirmed, setInspectionLocationConfirmed] = useState(false)
  const [inspectionNearbyRadius, setInspectionNearbyRadius] = useState(3)
  const [inspectionEvidence, setInspectionEvidence] = useState<any[]>([])
  const [inspFindings, setInspFindings] = useState('')
  const [inspRecAction, setInspRecAction] = useState('')
  const [inspStatus, setInspStatus] = useState('')
  const [inspReviewNotes, setInspReviewNotes] = useState('')
  const [inspectionPriority, setInspectionPriority] = useState('MEDIUM')
  const [inspectionInstructions, setInspectionInstructions] = useState('')
  const [evidenceFiles, setEvidenceFiles] = useState<File[]>([])
  const [showNewInspection, setShowNewInspection] = useState(false)
  const [newInspReportId, setNewInspReportId] = useState('')
  const [newInspWaterBodyId, setNewInspWaterBodyId] = useState('')
  const [newInspOfficerId, setNewInspOfficerId] = useState('')
  const [newInspPriority, setNewInspPriority] = useState('HIGH')
  const [newInspScheduledAt, setNewInspScheduledAt] = useState('')
  const [newInspDeadline, setNewInspDeadline] = useState('')
  const [newInspInstructions, setNewInspInstructions] = useState('')
  const [newInspectionLatitude, setNewInspectionLatitude] = useState<number | null>(null)
  const [newInspectionLongitude, setNewInspectionLongitude] = useState<number | null>(null)
  const [newInspectionLocationConfirmed, setNewInspectionLocationConfirmed] = useState(false)
  const [newInspectionNearbyRadius, setNewInspectionNearbyRadius] = useState(3)

  const [selectedAction, setSelectedAction] = useState<any | null>(null)
  const [actionNotes, setActionNotes] = useState('')
  const [actionLocationConfirmed, setActionLocationConfirmed] = useState(false)
  const [showNewAction, setShowNewAction] = useState(false)
  const [newActionTitle, setNewActionTitle] = useState('')
  const [newActionDesc, setNewActionDesc] = useState('')
  const [newActionTeam, setNewActionTeam] = useState('')
  const [newActionPriority, setNewActionPriority] = useState('HIGH')
  const [newActionReportId, setNewActionReportId] = useState('')
  const [newActionInspectionId, setNewActionInspectionId] = useState('')
  const [newActionOfficerId, setNewActionOfficerId] = useState('')
  const [newActionDueDate, setNewActionDueDate] = useState('')
  const [actionEvidence, setActionEvidence] = useState<any[]>([])
  const [actionEvidenceFiles, setActionEvidenceFiles] = useState<File[]>([])
  const [actionReviewNotes, setActionReviewNotes] = useState('')
  const [extensionDate, setExtensionDate] = useState('')
  const [extensionReason, setExtensionReason] = useState('')
  const [actionAssignedOfficerId, setActionAssignedOfficerId] = useState('')
  const [actionDueDate, setActionDueDate] = useState('')
  const reportFetchVersion = useRef(0)

  useEffect(() => {
    if (slug !== 'reports') return
    const timer = window.setTimeout(() => { setReportsPage(0); setReportSearch(reportSearchInput.trim()) }, 300)
    return () => window.clearTimeout(timer)
  }, [slug, reportSearchInput])

  useEffect(() => {
    if (slug !== 'reports' || !isAdmin) return
    let active = true
    setReportSummaryLoading(true); setReportSummaryError('')
    const count = (params: Record<string, string>) => reportApi.list({ page: 0, size: 1, ...params })
      .then((response) => Number(response.data?.data?.totalElements || 0))
    Promise.all([
      count({}), count({ status: 'SUBMITTED' }).then((value) => value), count({ status: 'PENDING_REVIEW' }),
      count({ status: 'INSPECTION_ASSIGNED' }), count({ status: 'ACTION_IN_PROGRESS' }), count({ status: 'RESOLVED' }),
      count({ severity: 'HIGH' }), count({ severity: 'CRITICAL' }),
    ]).then(([total, submitted, pending, inspection, inProgress, resolved, high, critical]) => {
      if (active) setReportSummary({ total, pending: submitted + pending, inspection, inProgress, resolved, highPriority: high + critical })
    }).catch((error) => { if (active) setReportSummaryError(apiErrorMessage(error, 'Report summary is temporarily unavailable.')) })
      .finally(() => { if (active) setReportSummaryLoading(false) })
    return () => { active = false }
  }, [slug, isAdmin, refreshKey, reportSummaryRetry])

  const [selectedUser, setSelectedUser] = useState<any | null>(null)
  const [showNewReading, setShowNewReading] = useState(false)
  const [wqWaterBodyId, setWqWaterBodyId] = useState('')
  const [wqLocation, setWqLocation] = useState('')
  const [wqLatitude, setWqLatitude] = useState<number | null>(null)
  const [wqLongitude, setWqLongitude] = useState<number | null>(null)
  const [wqLocationConfirmed, setWqLocationConfirmed] = useState(false)
  const [wqNearbyRadius, setWqNearbyRadius] = useState(3)
  const [wqPh, setWqPh] = useState('7.2')
  const [wqDo, setWqDo] = useState('6.8')
  const [wqTurbidity, setWqTurbidity] = useState('6.5')

  const urlSearch = useMemo(() => new URLSearchParams(search).get('q') || '', [search])
  const urlInspectionId = useMemo(() => new URLSearchParams(search).get('inspectionId') || '', [search])

  useEffect(() => {
    if (slug !== 'users') return
    const timer = window.setTimeout(() => { setUsersPage(0); setUsersSearch(usersSearchInput) }, 300)
    return () => window.clearTimeout(timer)
  }, [slug, usersSearchInput])

  const loadSectionData = () => {
    if (slug !== 'reports') reportFetchVersion.current += 1
    if (['report', 'hotspots', 'water-quality', 'inspections', 'actions'].includes(slug)) {
      waterBodyApi.list().then((res) => setWaterBodies(res.data?.data ?? [])).catch(() => {})
    }
    if (slug === 'hotspots') {
      hotspotApi.list().then((res) => setHotspotsList(res.data?.data ?? [])).catch(() => {})
      hotspotApi.stats().then((res) => setHotspotStats(res.data?.data ?? null)).catch(() => {})
    } else if (slug === 'water-quality') {
      waterQualityApi.list({ size: 20 }).then((res) => setReadingsList(res.data?.data?.content ?? [])).catch(() => {})
      waterQualityApi.dataSources().then((res) => {
        const sources = res.data?.data ?? []
        setWaterQualitySources(sources)
        setWqDataSourceId((current) => current || String(sources[0]?.id ?? ''))
      }).catch(() => {})
    } else if (slug === 'analytics') {
      dashboardApi.overview().then((res) => setAnalyticsData(res.data?.data ?? null)).catch(() => {})
    } else if (slug === 'profile' && isLoggedIn()) {
      userApi.getMe().then((res) => {
        const u = res.data?.data
        if (u) {
          setProfileName(u.fullName || '')
          setProfilePhone(u.phone || '')
          setProfileEmail(u.email || '')
          setProfileRole(u.role || '')
        }
      }).catch(() => {})
    } else if (slug === 'reports' && isLoggedIn()) {
      const version = ++reportFetchVersion.current
      setReportsLoading(true)
      setReportsError('')
      setReportsList([])
      reportApi.list({
        page: reportsPage,
        size: 25,
        ...(urlSearch ? { search: urlSearch } : {}),
        ...(reportSearch ? { search: reportSearch } : {}),
        ...(reportStatusFilter ? { status: reportStatusFilter } : {}),
        ...(reportCategoryFilter ? { category: reportCategoryFilter } : {}),
        ...(reportSeverityFilter ? { severity: reportSeverityFilter } : {}),
        ...(reportFromDate ? { fromDate: new Date(`${reportFromDate}T00:00:00`).toISOString() } : {}),
        ...(reportToDate ? { toDate: new Date(`${reportToDate}T23:59:59.999`).toISOString() } : {}),
        ...(reportSort === 'oldest' ? { sortBy: 'createdAt', sortDir: 'ASC' } : reportSort === 'priority' ? { sortBy: 'severity', sortDir: 'ASC' } : { sortBy: 'createdAt', sortDir: 'DESC' }),
      }).then((res) => {
        if (version !== reportFetchVersion.current) return
        const page = res.data?.data
        setReportsList(page?.content ?? [])
        setReportsTotalPages(page?.totalPages ?? 0)
        setReportsTotalElements(page?.totalElements ?? 0)
      })
        .catch((error) => { if (version === reportFetchVersion.current) { setReportsList([]); setReportsTotalPages(0); setReportsTotalElements(0); setReportsError(apiErrorMessage(error, 'Unable to load reports.')) } })
        .finally(() => { if (version === reportFetchVersion.current) setReportsLoading(false) })
      if (isStaff) userApi.officers().then((res) => setOfficersList(res.data?.data ?? [])).catch(() => {})
    } else if ((slug === 'inspections' || slug === 'history') && isLoggedIn()) {
      setQueueLoading(true); setQueueError('')
      inspectionApi.list({ page: inspectionPage, size: 25 }).then((res) => { setInspectionsList(res.data?.data?.content ?? []); setInspectionTotalPages(res.data?.data?.totalPages ?? 1) })
        .catch((error) => { setInspectionsList([]); setQueueError(apiErrorMessage(error, 'Unable to load inspections.')) })
        .finally(() => setQueueLoading(false))
      if (isAdmin) {
        userApi.officers().then((res) => setOfficersList(res.data?.data ?? [])).catch(() => {})
        reportApi.list({ size: 25 }).then((res) => setReportsList(res.data?.data?.content ?? [])).catch(() => {})
      }
    } else if (slug === 'actions' && isLoggedIn()) {
      setQueueLoading(true); setQueueError('')
      actionApi.list({ size: 25 }).then((res) => setActionsList(res.data?.data?.content ?? []))
        .catch((error) => { setActionsList([]); setQueueError(apiErrorMessage(error, 'Unable to load corrective actions.')) })
        .finally(() => setQueueLoading(false))
      if (isAdmin) {
        reportApi.list({ size: 25 }).then((res) => setReportsList(res.data?.data?.content ?? [])).catch(() => {})
        inspectionApi.list({ size: 25 }).then((res) => setInspectionsList(res.data?.data?.content ?? [])).catch(() => {})
        userApi.officers().then((res) => setOfficersList(res.data?.data ?? [])).catch(() => {})
      }
    } else if (slug === 'notifications' && isLoggedIn()) {
      const refreshNotifications = () => notificationApi.list({ size: 25 }).then((res) => setNotificationsList(res.data?.data?.content ?? []))
        .catch((error) => { setNotificationsList([]); setQueueError(apiErrorMessage(error, 'Unable to load notifications.')) })
      setQueueLoading(true); setQueueError('')
      refreshNotifications().finally(() => setQueueLoading(false))
    } else if (slug === 'users' && isLoggedIn()) {
      setUsersLoading(true); setUsersError('')
      userApi.list({ size: 25, page: usersPage, ...(usersRoleFilter ? { role: usersRoleFilter } : {}), ...(usersSearch.trim() ? { search: usersSearch.trim() } : {}) })
        .then((res) => {
          const page = res.data?.data
          if (!Array.isArray(page?.content)) throw new Error('User management returned an unexpected response. Retry or contact support.')
          setUsersList(page.content)
          setUsersTotal(page.totalElements ?? page.content.length)
        })
        .catch((error) => { setUsersList([]); setUsersTotal(0); setUsersError(apiErrorMessage(error, 'Unable to load users.')) })
        .finally(() => setUsersLoading(false))
    }
  }

  useEffect(() => {
    setSelectedReport(null)
    setSelectedInspection(null)
    setSelectedAction(null)
    setSelectedUser(null)
    setShowNewInspection(false)
    setShowNewAction(false)
    setShowNewReading(false)
  }, [slug])

  useEffect(() => {
    loadSectionData()
  }, [slug, urlSearch, reportSearch, reportSort, reportStatusFilter, reportCategoryFilter, reportSeverityFilter, reportFromDate, reportToDate, reportsPage, refreshKey, reportsRetry, usersPage, usersRoleFilter, usersSearch, usersRetry, inspectionPage])

  const showToast = (msg: string) => {
    setToastMsg(msg)
    setSaved(true)
  }

  const handleReportSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!isLoggedIn()) {
      showToast('Please sign in first to submit a report to the database.')
      return
    }
    if (lat === null || lng === null || !reportLocationConfirmed) {
      showToast('Choose and confirm the report location on the map before submitting.')
      return
    }
    setSubmitting(true)
    try {
      const formData = new FormData()
      const payload = {
        category: categoryToEnum[category] || 'OTHER',
        severity,
        description,
        locationText,
        latitude: lat,
        longitude: lng,
        waterBodyId: waterBodyId ? Number(waterBodyId) : null,
      }
      formData.append('report', new Blob([JSON.stringify(payload)], { type: 'application/json' }))
      reportMedia.forEach((file) => formData.append('images', file))

      setReportUploadProgress(0)
      const res = await reportApi.create(formData, { onUploadProgress: (event: any) => {
        if (event.total) setReportUploadProgress(Math.round((event.loaded / event.total) * 100))
      } })
      const created = res.data?.data
      if (!created?.id || !created.reportCode) throw new Error('The server response did not include the saved report.')
      setCategory(''); setSeverity('MEDIUM'); setLocationText(''); geocodedReportAddress.current = ''; setDescription(''); setReportMedia([]); setLat(null); setLng(null); setReportLocationConfirmed(false)
      setReportsList((current) => [created, ...current.filter((report) => report.id !== created.id)])
      navigate('/app/reports')
      showToast(`Report ${created.reportCode} submitted and saved.`)
    } catch (err: any) {
      showToast(apiErrorMessage(err, err.message || 'Failed to submit report.'))
    } finally {
      setSubmitting(false)
      setReportUploadProgress(null)
    }
  }

  const openReportDetail = async (report: any) => {
    setSelectedReport(report)
    setResolutionSummary(report.resolutionSummary || '')
    setResolutionReviewNotes(report.resolutionReviewNotes || '')
    setStatusRemarks('')
    setRejectionReason('')
    setAssignOfficerId(report.assignedOfficerId ? String(report.assignedOfficerId) : '')
    setReportHistoryLoading(true)
    setReportHistoryError('')
    setReportRelatedInspections([]); setReportRelatedActions([])
    try {
      const [detail, history, inspections, actions] = await Promise.allSettled([
        reportApi.getById(report.id), reportApi.getHistory(report.id), inspectionApi.list({ page: 0, size: 100 }), actionApi.list({ page: 0, size: 100 }),
      ])
      if (detail.status === 'fulfilled') setSelectedReport(detail.value.data?.data ?? report)
      else setReportHistoryError(apiErrorMessage(detail.reason, 'Unable to load report details.'))
      if (history.status === 'fulfilled') setReportHistory(history.value.data?.data ?? [])
      else setReportHistoryError((current) => [current, apiErrorMessage(history.reason, 'Unable to load report history.')].filter(Boolean).join(' '))
      if (inspections.status === 'fulfilled') setReportRelatedInspections((inspections.value.data?.data?.content ?? []).filter((item: any) => Number(item.reportId) === Number(report.id)))
      if (actions.status === 'fulfilled') setReportRelatedActions((actions.value.data?.data?.content ?? []).filter((item: any) => Number(item.reportId) === Number(report.id)))
    } finally {
      setReportHistoryLoading(false)
    }
  }

  const handleUpdateReportStatus = async (nextStatus: string) => {
    if (!selectedReport || reportActionPending) return
    const confirmation = nextStatus === 'REJECTED' ? 'Reject this report? This action will be recorded in its history.'
      : nextStatus === 'RESOLVED' ? 'Mark this report resolved? This action will be recorded in its history.'
        : `Update this report to ${formatEnum(nextStatus)}?`
    if (!window.confirm(confirmation)) return
    setReportActionPending(true)
    try {
      const res = await reportApi.updateStatus(selectedReport.id, {
        status: nextStatus,
        ...(nextStatus === 'REJECTED' ? { rejectionReason: rejectionReason || 'Rejected by authority review' } : {}),
        ...(assignOfficerId ? { assignedOfficerId: Number(assignOfficerId) } : {}),
        remarks: statusRemarks || `Status updated to ${formatEnum(nextStatus)}`,
      })
      const updated = res.data?.data
      setSelectedReport(updated)
      setReportsList((prev) => prev.map((r) => (r.id === updated.id ? updated : r)))
      const hist = await reportApi.getHistory(updated.id)
      setReportHistory(hist.data?.data ?? [])
      setReportSummaryRetry((value) => value + 1)
      showToast(`Report ${updated.reportCode} updated to ${formatEnum(nextStatus)}`)
    } catch (err: any) {
      showToast(apiErrorMessage(err, 'Failed to update report status.'))
    } finally { setReportActionPending(false) }
  }

  const approveIssueResolution = async () => {
    if (!selectedReport || resolutionPending || !resolutionSummary.trim()) return
    setResolutionPending(true)
    try {
      const response = await reportResolutionApi.approve(selectedReport.id, resolutionSummary.trim())
      setSelectedReport(response.data?.data)
      setReportsList((rows) => rows.map((row) => row.id === selectedReport.id ? response.data.data : row))
      setResolutionSummary('')
      const history = await reportApi.getHistory(selectedReport.id)
      setReportHistory(history.data?.data ?? [])
      showToast(`Issue ${response.data?.data?.reportCode} marked resolved.`)
    } catch (error) { showToast(apiErrorMessage(error, 'Issue resolution could not be approved.')) }
    finally { setResolutionPending(false) }
  }

  const rejectIssueResolution = async () => {
    if (!selectedReport || resolutionPending || !resolutionReviewNotes.trim()) return
    setResolutionPending(true)
    try {
      const response = await reportResolutionApi.reject(selectedReport.id, resolutionReviewNotes.trim())
      setSelectedReport(response.data?.data)
      setReportsList((rows) => rows.map((row) => row.id === selectedReport.id ? response.data.data : row))
      const history = await reportApi.getHistory(selectedReport.id)
      setReportHistory(history.data?.data ?? [])
      showToast('Resolution returned to the Field Officer for follow-up.')
    } catch (error) { showToast(apiErrorMessage(error, 'Resolution review could not be saved.')) }
    finally { setResolutionPending(false) }
  }

  const openInspectionDetail = async (ins: any) => {
    setInspectionSaveError('')
    const requestedId = String(ins.id)
    lastUrlInspectionId.current = requestedId
    const params = new URLSearchParams(search)
    if (params.get('inspectionId') !== requestedId) {
      params.set('inspectionId', requestedId)
      navigate({ pathname, search: params.toString() }, { replace: true })
    }
    let current = ins
    try {
      const detail = await inspectionApi.getById(Number(ins.id))
      current = detail.data?.data ?? ins
    } catch (error) {
      setInspectionSaveError(apiErrorMessage(error, 'Inspection details could not be loaded.'))
    }
    ins = current
    setSelectedInspection(ins)
    setInspectionLatitude(ins.latitude ?? null)
    setInspectionLongitude(ins.longitude ?? null)
    setInspectionLocationChanged(false)
    setInspectionLocationConfirmed(false)
    setNewInspOfficerId(String(ins.assignedOfficerId || ''))
    setNewInspScheduledAt(ins.scheduledAt ? new Date(ins.scheduledAt).toISOString().slice(0, 16) : '')
    setNewInspDeadline(ins.deadline ? new Date(ins.deadline).toISOString().slice(0, 16) : '')
    setInspectionPriority(ins.priority || 'MEDIUM')
    setInspectionInstructions(ins.instructions || '')
    setInspFindings(ins.findings || '')
    setInspRecAction(ins.recommendedAction || '')
    setInspObservedSeverity(ins.observedSeverity || ins.reportSeverity || '')
    setInspAdditionalObservations(ins.additionalObservations || '')
    setInspInspectionAt(ins.inspectionAt ? new Date(ins.inspectionAt).toISOString().slice(0, 16) : '')
    setInspActionRequired(ins.correctiveActionRequired == null ? '' : String(ins.correctiveActionRequired))
    setInspResolutionJustification(ins.resolutionJustification || '')
    setResolutionSummary('')
    setInspStatus('')
    setInspReviewNotes(ins.reviewNotes || '')
    setEvidenceFiles([])
    try {
      const ev = await inspectionApi.getEvidence(ins.id)
      setInspectionEvidence(ev.data?.data ?? [])
    } catch (error) {
      setInspectionEvidence([])
      setInspectionSaveError(apiErrorMessage(error, 'Inspection evidence could not be loaded.'))
    }
    try {
      const actions = await actionApi.list({ page: 0, size: 100 })
      setInspectionActions((actions.data?.data?.content ?? []).filter((action: any) => Number(action.inspectionId) === Number(ins.id)))
    } catch (error) { setInspectionActions([]); setInspectionSaveError(apiErrorMessage(error, 'Corrective actions could not be loaded.')) }
  }

  useEffect(() => {
    if (slug !== 'inspections' || !urlInspectionId || lastUrlInspectionId.current === urlInspectionId) return
    lastUrlInspectionId.current = urlInspectionId
    void openInspectionDetail({ id: Number(urlInspectionId) })
  }, [slug, urlInspectionId])

  useEffect(() => {
    if (selectedInspection) selectedInspectionPanel.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }, [selectedInspection?.id])

  useEffect(() => {
    if (!selectedInspection || (slug !== 'inspections' && slug !== 'history')) return
    let active = true
    Promise.allSettled([
      inspectionApi.getById(Number(selectedInspection.id)),
      actionApi.list({ page: 0, size: 100 }),
    ]).then(([inspectionResult, actionResult]) => {
      if (!active) return
      if (inspectionResult.status === 'fulfilled' && inspectionResult.value.data?.data) {
        setSelectedInspection((current: any) => current?.id === selectedInspection.id ? inspectionResult.value.data.data : current)
      }
      if (actionResult.status === 'fulfilled') {
        const allActions = actionResult.value.data?.data?.content ?? []
        setInspectionActions(allActions.filter((action: any) => Number(action.inspectionId) === Number(selectedInspection.id)))
      }
    })
    return () => { active = false }
  }, [selectedInspection?.id, refreshKey, slug])

  const closeInspectionDetail = () => {
    setSelectedInspection(null)
    lastUrlInspectionId.current = ''
    const params = new URLSearchParams(search)
    params.delete('inspectionId')
    navigate({ pathname, search: params.toString() }, { replace: true })
  }

  const saveInspection = async (nextStatus?: string) => {
    if (!selectedInspection || inspectionSaving) return
    if (nextStatus === 'READY_FOR_REVIEW' && (!inspFindings.trim() || !inspObservedSeverity || inspActionRequired === ''
      || (inspActionRequired === 'false' && !inspResolutionJustification.trim())
      || (inspActionRequired === 'true' && !inspRecAction.trim()))) {
      setInspectionSaveError('Complete findings, severity, action decision and any required justification before submission.'); return
    }
    if (inspectionLocationChanged && !inspectionLocationConfirmed) { showToast('Confirm the inspection location before saving.'); return }
    setInspectionSaving(true)
    setInspectionSaveError('')
    try {
      const updatePayload = {
        findings: inspFindings,
        recommendedAction: inspRecAction,
        additionalObservations: inspAdditionalObservations,
        observedSeverity: inspObservedSeverity || undefined,
        inspectionAt: inspInspectionAt ? new Date(inspInspectionAt).toISOString() : undefined,
        correctiveActionRequired: inspActionRequired === '' ? undefined : inspActionRequired === 'true',
        resolutionJustification: inspResolutionJustification || undefined,
        ...(isAdmin ? {
          reviewNotes: inspReviewNotes || undefined,
          assignedOfficerId: newInspOfficerId ? Number(newInspOfficerId) : undefined,
          scheduledAt: newInspScheduledAt ? new Date(newInspScheduledAt).toISOString() : undefined,
          deadline: newInspDeadline ? new Date(newInspDeadline).toISOString() : undefined,
          priority: inspectionPriority,
          instructions: inspectionInstructions,
        } : {}),
        ...(inspectionLocationChanged && inspectionLatitude !== null && inspectionLongitude !== null
          ? { latitude: inspectionLatitude, longitude: inspectionLongitude } : {}),
      }
      let res = await inspectionApi.update(selectedInspection.id, {
        ...updatePayload,
        ...(!nextStatus && (inspStatus || undefined) ? { status: inspStatus } : {}),
      })
      const updated = res.data?.data
      setSelectedInspection(updated)
      setInspectionsList((prev) => prev.map((x) => (x.id === updated.id ? updated : x)))
      if (evidenceFiles.length) {
        const fd = new FormData()
        evidenceFiles.forEach((file) => fd.append('images', file))
        const evRes = await inspectionApi.uploadEvidence(updated.id, fd)
        setInspectionEvidence((prev) => [...prev, ...(evRes.data?.data ?? [])])
        setEvidenceFiles([])
      }
      if (nextStatus) {
        res = await inspectionApi.update(selectedInspection.id, { status: nextStatus })
        setSelectedInspection(res.data?.data)
        setInspectionsList((prev) => prev.map((x) => x.id === res.data?.data?.id ? res.data.data : x))
      }
      setInspStatus('')
      setInspectionLocationChanged(false)
      setInspectionLocationConfirmed(false)
      showToast(nextStatus === 'IN_PROGRESS' ? 'Inspection started.' : nextStatus === 'READY_FOR_REVIEW' ? 'Inspection submitted for Admin review.' : `Inspection ${updated.inspectionCode} findings saved`)
    } catch (err: any) {
      setInspectionSaveError(apiErrorMessage(err, 'Failed to update inspection. Your changes are still available; please retry.'))
    } finally { setInspectionSaving(false) }
  }

  const handleUpdateInspection = (e: React.FormEvent) => { e.preventDefault(); void saveInspection() }

  const submitResolutionRequest = async () => {
    if (!selectedInspection?.reportId || !resolutionSummary.trim() || resolutionPending) {
      setInspectionSaveError('Enter a resolution summary before requesting final approval.'); return
    }
    setResolutionPending(true); setInspectionSaveError('')
    try {
      const result = await reportResolutionApi.request(selectedInspection.reportId, resolutionSummary.trim())
      const report = result.data?.data
      setSelectedInspection((current: any) => current ? { ...current, resolutionSummary: report?.resolutionSummary, resolutionRequestedAt: report?.resolutionRequestedAt, resolutionReviewStatus: report?.resolutionReviewStatus, resolutionReviewNotes: report?.resolutionReviewNotes, reportStatus: report?.status } : current)
      showToast('Resolution recommendation sent to Admin for approval.')
      setResolutionSummary('')
    } catch (error) { setInspectionSaveError(apiErrorMessage(error, 'Resolution request could not be submitted.')) }
    finally { setResolutionPending(false) }
  }

  const handleCreateInspection = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!newInspOfficerId) { showToast('Select a field officer'); return }
    if ((newInspectionLatitude !== null || newInspectionLongitude !== null) && !newInspectionLocationConfirmed) { showToast('Confirm the inspection location before assigning it.'); return }
    try {
      const res = await inspectionApi.create({
        reportId: newInspReportId ? Number(newInspReportId) : null,
        waterBodyId: newInspWaterBodyId ? Number(newInspWaterBodyId) : null,
        assignedOfficerId: Number(newInspOfficerId),
        priority: newInspPriority,
        scheduledAt: newInspScheduledAt ? new Date(newInspScheduledAt).toISOString() : null,
        deadline: newInspDeadline ? new Date(newInspDeadline).toISOString() : null,
        instructions: newInspInstructions,
        ...(newInspectionLocationConfirmed && newInspectionLatitude !== null && newInspectionLongitude !== null
          ? { latitude: newInspectionLatitude, longitude: newInspectionLongitude } : {}),
      })
      setInspectionsList((prev) => [res.data?.data, ...prev])
      setShowNewInspection(false)
      showToast(`Inspection ${res.data?.data?.inspectionCode} assigned`)
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to create inspection.')
    }
  }

  const handleUpdateAction = async (nextStatus: string) => {
    if (!selectedAction) return
    try {
      const res = await actionApi.update(selectedAction.id, {
        status: nextStatus,
        completionNotes: actionNotes || undefined,
        reviewNotes: actionReviewNotes || undefined,
        workLocationConfirmed: actionLocationConfirmed,
      })
      const updated = res.data?.data
      setSelectedAction(updated)
      setActionsList((prev) => prev.map((a) => (a.id === updated.id ? updated : a)))
      setInspectionActions((prev) => prev.map((a) => (a.id === updated.id ? updated : a)))
      showToast(`Action ${updated.actionCode} marked ${formatEnum(nextStatus)}`)
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to update corrective action.')
    }
  }

  const saveActionAssignment = async () => {
    if (!selectedAction) return
    try {
      const response = await actionApi.update(selectedAction.id, {
        assignedOfficerId: actionAssignedOfficerId ? Number(actionAssignedOfficerId) : undefined,
        dueDate: actionDueDate ? new Date(actionDueDate).toISOString() : undefined,
      })
      setSelectedAction(response.data?.data)
      setActionsList((prev) => prev.map((a) => a.id === response.data?.data?.id ? response.data.data : a))
      showToast('Corrective action assignment and deadline saved.')
    } catch (error: any) { showToast(apiErrorMessage(error, 'Unable to update corrective action assignment.')) }
  }

  const handleCreateAction = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!newActionOfficerId) { showToast('Assign an active Field Officer to this action.'); return }
    try {
      const res = await actionApi.create({
        reportId: newActionReportId ? Number(newActionReportId) : null,
        inspectionId: newActionInspectionId ? Number(newActionInspectionId) : null,
        assignedOfficerId: newActionOfficerId ? Number(newActionOfficerId) : undefined,
        dueDate: newActionDueDate ? new Date(newActionDueDate).toISOString() : null,
        title: newActionTitle,
        description: newActionDesc,
        responsibleTeam: newActionTeam,
        priority: newActionPriority,
      })
      setActionsList((prev) => [res.data?.data, ...prev])
      setShowNewAction(false)
      setNewActionTitle(''); setNewActionDesc(''); setNewActionTeam('')
      showToast(`Corrective action ${res.data?.data?.actionCode} created`)
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to create corrective action.')
    }
  }

  const submitExtensionRequest = async () => {
    if (!selectedAction || !extensionDate || !extensionReason.trim()) { showToast('Provide a requested due date and reason.'); return }
    try {
      const response = await actionApi.update(selectedAction.id, {
        extensionRequestedDueDate: new Date(extensionDate).toISOString(),
        extensionRequestNotes: extensionReason.trim(),
      })
      setSelectedAction(response.data?.data)
      setExtensionDate(''); setExtensionReason('')
      showToast('Deadline extension request sent for authority review.')
    } catch (error: any) { showToast(apiErrorMessage(error, 'Unable to request a deadline extension.')) }
  }

  const handleActionEvidenceUpload = async () => {
    if (!selectedAction || !actionEvidenceFiles.length) return
    try {
      const form = new FormData(); actionEvidenceFiles.forEach((file) => form.append('images', file))
      const response = await actionApi.uploadEvidence(selectedAction.id, form)
      setActionEvidence((prev) => [...prev, ...(response.data?.data ?? [])])
      setActionEvidenceFiles([])
      showToast('Completion evidence uploaded.')
    } catch (error: any) { showToast(apiErrorMessage(error, 'Unable to upload action evidence.')) }
  }

  const handleCreateReading = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!wqWaterBodyId) { showToast('Select a waterbody'); return }
    if (!wqDataSourceId) { showToast('Select the source for this sample'); return }
    if (wqLatitude === null || wqLongitude === null || !wqLocationConfirmed) { showToast('Select and confirm the sample location on the map.'); return }
    const wb = waterBodies.find((w) => String(w.id) === wqWaterBodyId)
    try {
      const res = await waterQualityApi.create({
        waterBodyId: Number(wqWaterBodyId),
        dataSourceId: Number(wqDataSourceId),
        sampledAt: new Date().toISOString(),
        samplingLocation: wqLocation || (wb ? `${wb.name} Station` : 'Bhopal Sampling Point'),
        latitude: wqLatitude,
        longitude: wqLongitude,
        isSimulated: waterQualitySources.find((source) => String(source.id) === wqDataSourceId)?.sourceType === 'SIMULATED',
        measurements: [
          { parameter: 'PH', value: Number(wqPh), unit: 'pH' },
          { parameter: 'DISSOLVED_OXYGEN', value: Number(wqDo), unit: 'mg/L' },
          { parameter: 'TURBIDITY', value: Number(wqTurbidity), unit: 'NTU' },
        ],
      })
      setReadingsList((prev) => [res.data?.data, ...prev])
      setShowNewReading(false)
      setWqLocation('')
      showToast(`Reading ${res.data?.data?.sampleCode} recorded`)
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to record reading.')
    }
  }

  const layerCycle = ['All', 'waterbody', 'report', 'hotspot', 'inspection', 'sampling_point']
  const cycleLayer = () => {
    const idx = layerCycle.indexOf(layerTypeFilter)
    setLayerTypeFilter(layerCycle[(idx + 1) % layerCycle.length])
  }

  if (slug === 'map') {
    return (
      <div className="page-content map-page">
        <SectionTitle eyebrow="BHOPAL REGION · GIS INTELLIGENCE" title="Live monitoring map" description="Explore reports, sampling points and potential hotspots across the region." action={<button className="button-secondary" onClick={cycleLayer}><Layers3 size={15} />Layer: {layerTypeFilter === 'All' ? 'All layers' : formatEnum(layerTypeFilter)}</button>} />
        <div className="map-toolbar">
          <label><Search size={15} /><input value={mapQuery} onChange={(e) => setMapQuery(e.target.value)} placeholder="Search a lake or location…" /></label>
          <select aria-label="Priority filter" value={filter} onChange={(e) => setFilter(e.target.value)}><option>All priorities</option><option>High priority</option><option>Medium priority</option></select>
          <select aria-label="Report category filter" value={mapCategory} onChange={(e) => setMapCategory(e.target.value)}><option value="">All categories</option>{Object.values(categoryToEnum).map((value) => <option key={value} value={value}>{formatEnum(value)}</option>)}</select>
          <select aria-label="Report severity filter" value={mapSeverity} onChange={(e) => setMapSeverity(e.target.value)}><option value="">All severity</option>{['LOW','MEDIUM','HIGH','CRITICAL'].map((value) => <option key={value} value={value}>{formatEnum(value)}</option>)}</select>
          <select aria-label="Report status filter" value={mapStatus} onChange={(e) => setMapStatus(e.target.value)}><option value="">All statuses</option>{['SUBMITTED','PENDING_REVIEW','VERIFIED','REJECTED','INSPECTION_ASSIGNED','ACTION_IN_PROGRESS','RESOLVED'].map((value) => <option key={value} value={value}>{formatEnum(value)}</option>)}</select>
          <label>From<input aria-label="Map reports from date" type="date" value={mapFromDate} onChange={(e) => setMapFromDate(e.target.value)} /></label>
          <label>To<input aria-label="Map reports to date" type="date" value={mapToDate} onChange={(e) => setMapToDate(e.target.value)} /></label>
          <button className="button-secondary" onClick={() => { setFilter('All priorities'); setLayerTypeFilter('All'); setMapQuery(''); setMapCategory(''); setMapSeverity(''); setMapStatus(''); setMapFromDate(''); setMapToDate(''); showToast('Map filters reset') }}><CalendarDays size={15} />Reset filters</button>
          <button className="button-secondary" onClick={cycleLayer}><SlidersHorizontal size={15} />{layerTypeFilter === 'All' ? 'All layers' : formatEnum(layerTypeFilter)}</button>
        </div>
        <div className="surface full-map-panel"><Suspense fallback={<div className="empty-state" role="status">Loading interactive map…</div>}><MiniMap large layerFilter={filter} layerTypeFilter={layerTypeFilter} searchQuery={mapQuery} categoryFilter={mapCategory} severityFilter={mapSeverity} statusFilter={mapStatus} fromDate={mapFromDate} toDate={mapToDate} /></Suspense></div>
        <div className="map-disclaimer"><Sparkles size={15} /><span><strong>GIS layers</strong> · Waterbody centers, report locations, sampling points, hotspots and staff inspection locations are served by the backend. Reported observations are not verified pollution findings.</span></div>
      </div>
    )
  }

  const isForm = slug === 'report'
  const isProfile = slug === 'profile'
  const isQuality = slug === 'water-quality'
  const isHotspot = slug === 'hotspots'
  const isAnalytics = slug === 'analytics'
  const heading = isForm ? 'Report pollution' : title

  const latestWQ = readingsList[0]
  const wqChartData = readingsList.slice(0, 6).reverse().map((r: any) => {
    const ph = r.measurements?.find((m: any) => m.parameter === 'PH')?.value ?? null
    const oxygen = r.measurements?.find((m: any) => m.parameter === 'DISSOLVED_OXYGEN')?.value ?? null
    return { d: new Date(r.sampledAt).toLocaleDateString('en-IN', { day: '2-digit', month: 'short' }), ph, oxygen }
  })

  const filteredInspections = inspectionsList.filter((ins: any) => {
    if (inspectionFilter === 'PENDING') return ['ASSIGNED', 'INFO_REQUESTED'].includes(ins.status)
    if (inspectionFilter === 'IN_PROGRESS') return ins.status === 'IN_PROGRESS'
    if (inspectionFilter === 'COMPLETED') return ['READY_FOR_REVIEW', 'COMPLETED', 'APPROVED', 'CLOSED'].includes(ins.status)
    if (inspectionFilter === 'OVERDUE') return ins.deadline && new Date(ins.deadline).getTime() < Date.now() && !['APPROVED', 'CLOSED', 'CANCELLED'].includes(ins.status)
    return true
  })

  const tableRows = slug === 'reports' && reportsList.length > 0
    ? reportsList.map((r: any, i: number) => ({ id: r.reportCode, raw: r, type: formatEnum(r.category), location: r.locationText, date: new Date(r.createdAt).toLocaleDateString('en-IN'), status: formatEnum(r.status), priority: formatEnum(r.severity), initials: r.reportCode.slice(-2), color: colors[i % colors.length] }))
    : (slug === 'inspections' || slug === 'history') && inspectionsList.length > 0
      ? filteredInspections.map((ins: any, i: number) => ({ id: ins.inspectionCode, raw: ins, type: ins.reportCategory ? formatEnum(ins.reportCategory) : ins.reportCode || 'Field inspection', location: ins.reportLocationText || ins.waterBodyName || 'Field location', date: new Date(ins.assignmentDate || ins.createdAt).toLocaleDateString('en-IN'), status: formatEnum(ins.status), priority: formatEnum(ins.observedSeverity || ins.reportSeverity || ins.priority), initials: 'IN', color: colors[i % colors.length] }))
      : slug === 'actions' && actionsList.length > 0
        ? actionsList.map((a: any, i: number) => ({ id: a.actionCode, raw: a, type: a.title, location: a.responsibleTeam, date: new Date(a.createdAt).toLocaleDateString('en-IN'), status: formatEnum(a.status), priority: formatEnum(a.priority), initials: 'CA', color: colors[i % colors.length] }))
        : slug === 'notifications' && notificationsList.length > 0
          ? notificationsList.map((n: any, i: number) => ({ id: `#${n.id}`, raw: n, type: n.title, location: n.message, date: new Date(n.createdAt).toLocaleDateString('en-IN'), status: n.isRead ? 'Read' : 'Unread', priority: 'Medium', initials: 'NT', color: colors[i % colors.length] }))
          : slug === 'users' && usersList.length > 0
            ? usersList.map((u: any, i: number) => ({ id: u.email, raw: u, type: u.fullName, location: formatEnum(u.role), date: new Date(u.createdAt).toLocaleDateString('en-IN'), status: u.active ? 'Active' : 'Inactive', priority: 'Medium', initials: u.fullName.slice(0, 2).toUpperCase(), color: colors[i % colors.length] }))
            : []

  const selectedActionLocation = selectedAction
    ? reportsList.find((report) => report.id === selectedAction.reportId)
      || inspectionsList.find((inspection) => inspection.id === selectedAction.inspectionId)
    : null

  const handleRowOpen = (r: any) => {
    if (!r.raw) { showToast('This record is unavailable. Refresh the list and try again.'); return }
    if (slug === 'reports') openReportDetail(r.raw)
    else if (slug === 'inspections' || slug === 'history') openInspectionDetail(r.raw)
    else if (slug === 'actions') {
      setSelectedAction(r.raw); setActionNotes(r.raw.completionNotes || ''); setActionReviewNotes(r.raw.reviewNotes || '')
      setActionLocationConfirmed(Boolean(r.raw.workLocationConfirmed))
      setActionAssignedOfficerId(r.raw.assignedOfficerId ? String(r.raw.assignedOfficerId) : '')
      setActionDueDate(r.raw.dueDate ? new Date(r.raw.dueDate).toISOString().slice(0, 16) : '')
      actionApi.getEvidence(r.raw.id).then((res) => setActionEvidence(res.data?.data ?? [])).catch((error) => {
        setActionEvidence([]); showToast(apiErrorMessage(error, 'Action evidence could not be loaded.'))
      })
    }
    else if (slug === 'users') setSelectedUser(r.raw)
    else if (slug === 'notifications') {
      if (!r.raw.isRead) {
        notificationApi.markRead(r.raw.id).then(() => {
          setNotificationsList((prev) => prev.map((n) => (n.id === r.raw.id ? { ...n, isRead: true } : n)))
          showToast('Notification marked as read')
        }).catch(() => {})
      } else {
        showToast(r.raw.message)
      }
    }
  }

  const openRelatedAction = (item: any) => {
    setSelectedAction(item)
    setActionNotes(item.completionNotes || '')
    setActionLocationConfirmed(Boolean(item.workLocationConfirmed))
    setActionReviewNotes(item.reviewNotes || '')
    setActionAssignedOfficerId(item.assignedOfficerId ? String(item.assignedOfficerId) : '')
    setActionDueDate(item.dueDate ? new Date(item.dueDate).toISOString().slice(0, 16) : '')
    actionApi.getEvidence(item.id).then((response) => setActionEvidence(response.data?.data ?? []))
      .catch((error) => { setActionEvidence([]); showToast(apiErrorMessage(error, 'Action evidence could not be loaded.')) })
  }

  const handleCreateButton = () => {
    if (slug === 'reports') navigate('/app/report')
    else if (slug === 'inspections' || slug === 'history') {
      if (!isAdmin) { showToast('Admin role required to assign new inspections'); return }
      setShowNewInspection((v) => !v)
    } else if (slug === 'actions') {
      if (!isAdmin) { showToast('Admin role required to create corrective actions'); return }
      setShowNewAction((v) => !v)
    }
  }

  const recentActivityItems = useMemo(() => {
    if (slug === 'reports' && reportsList.length > 0) {
      return reportsList.slice(0, 4).map((r, i) => ({
        title: `${formatEnum(r.status)}`,
        sub: `${r.reportCode} · ${r.locationText}`,
        time: new Date(r.updatedAt || r.createdAt).toLocaleDateString('en-IN'),
        c: ['mint', 'blue', 'amber', 'rose'][i % 4],
      }))
    }
    if ((slug === 'inspections' || slug === 'history') && inspectionsList.length > 0) {
      return inspectionsList.slice(0, 4).map((ins, i) => ({
        title: `Inspection ${formatEnum(ins.status)}`,
        sub: `${ins.inspectionCode} · ${ins.waterBodyName || 'Field site'}`,
        time: new Date(ins.createdAt).toLocaleDateString('en-IN'),
        c: ['mint', 'blue', 'amber', 'rose'][i % 4],
      }))
    }
    if (slug === 'actions' && actionsList.length > 0) {
      return actionsList.slice(0, 4).map((a, i) => ({
        title: `${formatEnum(a.status)}`,
        sub: `${a.actionCode} · ${a.responsibleTeam}`,
        time: new Date(a.createdAt).toLocaleDateString('en-IN'),
        c: ['mint', 'blue', 'amber', 'rose'][i % 4],
      }))
    }
    return []
  }, [slug, reportsList, inspectionsList, actionsList])

  return (
    <div className="page-content">
      <SectionTitle
        eyebrow={isHotspot ? 'AI-ASSISTED INSPECTION PRIORITY' : isQuality ? 'ENVIRONMENTAL MONITORING' : isAnalytics ? 'BHOPAL REGION · INSIGHTS' : 'WORKSPACE'}
        title={heading}
        description={isForm ? 'Help protect Bhopal’s lakes by sharing what you’ve observed.' : isHotspot ? 'Signals to help prioritize field inspections — not confirmed pollution events.' : isQuality ? 'Sample readings track simulated vs. verified data sources transparently.' : isAnalytics ? 'Operational indicators calculated from persisted platform records.' : `Manage ${heading.toLowerCase()} and coordinate action across the Bhopal region.`}
        action={!isForm && <button className="button-secondary" onClick={() => { loadSectionData(); showToast('Refreshed from backend') }}><CalendarDays size={15} />Refresh data</button>}
      />

      {isForm ? (
        <section className="surface form-panel">
          <form onSubmit={handleReportSubmit}>
            <div className="form-grid">
              <label>Pollution category
                <select required value={category} onChange={(e) => setCategory(e.target.value)}>
                  <option value="" disabled>Select a category</option>
                  {['Sewage discharge', 'Garbage dumping', 'Water discoloration', 'Unusual odour', 'Other'].map((x) => <option key={x}>{x}</option>)}
                </select>
              </label>
              <label>Severity level
                <select value={severity} onChange={(e) => setSeverity(e.target.value)}>
                  <option value="LOW">Low</option>
                  <option value="MEDIUM">Medium</option>
                  <option value="HIGH">High</option>
                  <option value="CRITICAL">Critical</option>
                </select>
              </label>
              <label>Location<input required value={locationText} onChange={(e) => { setLocationText(e.target.value); geocodedReportAddress.current = ''; setReportLocationConfirmed(false) }} placeholder="Lake, landmark or street" /></label>
              {waterBodies.length > 0 && (
                <label>Nearest waterbody (optional)
                  <select value={waterBodyId} onChange={(e) => {
                    const id = e.target.value
                    setWaterBodyId(id)
                    const wb = waterBodies.find((w) => String(w.id) === id)
                  }}>
                    <option value="">Auto / unspecified</option>
                    {waterBodies.map((wb) => <option key={wb.id} value={wb.id}>{wb.name}</option>)}
                  </select>
                </label>
              )}
              <div className="wide-field"><div className="cleanup-label">What did you observe?</div><Suspense fallback={<div className="empty-state">Loading voice input…</div>}><SpeechDescription value={description} onChange={setDescription} disabled={submitting} /></Suspense></div>
              <div className="wide-field"><MediaCapture label="Photo or video evidence · up to 5 files" files={reportMedia} onChange={setReportMedia} allowVideo maxFiles={5} /></div>
              <div className="wide-field"><div className="cleanup-label">Pin the report location</div><Suspense fallback={<div className="empty-state" role="status">Loading location map…</div>}><LocationPicker latitude={lat} longitude={lng} radiusKm={reportNearbyRadius} onRadiusChange={setReportNearbyRadius} onSelect={(latitude, longitude) => { setLat(latitude); setLng(longitude); if (geocodedReportAddress.current && locationText === geocodedReportAddress.current) setLocationText(''); geocodedReportAddress.current = ''; setReportLocationConfirmed(false) }} onCurrentLocation={(latitude, longitude, address) => { geocodedReportAddress.current = address; setLat(latitude); setLng(longitude); setLocationText(address); setReportLocationConfirmed(true); showToast('Current location detected and synchronized successfully.') }} onConfirm={() => setReportLocationConfirmed(true)} /></Suspense></div>
            </div>
            <div className="form-actions">
              <span>Your contact details are kept private.</span>
              <button className="button-primary" type="submit" disabled={submitting}><Plus size={16} />{submitting ? `Uploading${reportUploadProgress === null ? '…' : ` ${reportUploadProgress}%`}` : 'Submit report'}</button>
            </div>
          </form>
        </section>
      ) : isProfile ? (
        <section className="surface form-panel">
          <form onSubmit={(e) => {
            e.preventDefault()
            if (!isLoggedIn()) { showToast('Sign in to update your profile.'); return }
            userApi.updateMe({ fullName: profileName, phone: profilePhone })
              .then(() => showToast('Profile updated successfully.'))
              .catch(() => showToast('Failed to update profile.'))
          }}>
            <div className="form-grid">
              <label>Full name<input required value={profileName} onChange={(e) => setProfileName(e.target.value)} placeholder="Your name" /></label>
              <label>Email address<input disabled value={profileEmail} placeholder="Sign in to view email" /></label>
              <label>Phone number<input value={profilePhone} onChange={(e) => setProfilePhone(e.target.value)} placeholder="+91 00000 00000" /></label>
              <label>Role<input disabled value={profileRole ? formatEnum(profileRole) : 'Unavailable'} /></label>
            </div>
            <div className="form-actions">
              <span>Account managed via JalSetu AI authentication.</span>
              <button className="button-primary" type="submit">Save profile</button>
            </div>
          </form>
        </section>
      ) : isQuality ? (
        <div className="quality-page-grid">
          <div className="kpi-grid compact-kpis">
            {(latestWQ?.measurements?.length
              ? latestWQ.measurements.slice(0, 5).map((m: any) => ({ name: formatEnum(m.parameter), val: `${m.value} ${m.unit}`, status: formatEnum(m.status), sim: latestWQ.isSimulated }))
              : []).map((x: any) => (
              <article className="kpi-card" key={x.name}>
                <div className="kpi-top"><span>{x.name}</span><span className={`reading-state ${x.status === 'Monitor' ? 'monitor' : ''}`}>{x.status}</span></div>
                <div className="kpi-value">{x.val}</div>
                <div className="kpi-foot">{x.sim ? 'SIMULATED SAMPLE' : `${latestWQ?.provenance?.replaceAll('_', ' ') ?? 'UNVERIFIED SOURCE'} · ${latestWQ?.isVerified ? 'REVIEWED' : 'PENDING REVIEW'}`}</div>
              </article>
            ))}
          </div>
          <section className="surface chart-card">
            <div className="card-head">
              <div><h3>Water quality trends</h3><p>{latestWQ ? latestWQ.samplingLocation : 'No reading available'}</p></div>
              <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
                <span className="demo-tag">{latestWQ ? `${latestWQ.provenance?.replaceAll('_', ' ') ?? 'UNKNOWN SOURCE'}${latestWQ.isVerified ? ' · REVIEWED' : ''}` : 'NO DATA'}</span>
                {isStaff && <button className="button-secondary" onClick={() => setShowNewReading((v) => !v)}><Plus size={15} />Record reading</button>}
              </div>
            </div>
            <div className="chart-area tall-chart">
              <Suspense fallback={<div className="empty-state" role="status">Loading chart…</div>}><WaterQualityChart data={wqChartData} /></Suspense>
            </div>
          </section>
          {showNewReading && isStaff && (
            <section className="surface form-panel">
                  <div className="card-head"><div><h3>Record water quality sample</h3><p>Source is recorded separately from administrative review; this is not a live IoT feed.</p></div><button className="more-button" onClick={() => setShowNewReading(false)} aria-label="Close"><X size={17} /></button></div>
              <form onSubmit={handleCreateReading}>
                <div className="form-grid">
                  <label>Waterbody
                    <select required value={wqWaterBodyId} onChange={(e) => setWqWaterBodyId(e.target.value)}>
                      <option value="" disabled>Select waterbody</option>
                      {waterBodies.map((wb) => <option key={wb.id} value={wb.id}>{wb.name}{wb.isIllustrative ? ' · illustrative center' : ''}</option>)}
                    </select>
                  </label>
                  <div className="wide-field"><div className="cleanup-label">Sampling coordinates</div><Suspense fallback={<div className="empty-state" role="status">Loading location map…</div>}><LocationPicker latitude={wqLatitude} longitude={wqLongitude} radiusKm={wqNearbyRadius} onRadiusChange={setWqNearbyRadius} onSelect={(latitude, longitude) => { setWqLatitude(latitude); setWqLongitude(longitude); setWqLocationConfirmed(false) }} onConfirm={() => setWqLocationConfirmed(true)} /></Suspense></div>
                  <label>Sampling location<input required value={wqLocation} onChange={(e) => setWqLocation(e.target.value)} placeholder="e.g. East Bank Jetty" /></label>
                  <label>Data source<select required value={wqDataSourceId} onChange={(e) => setWqDataSourceId(e.target.value)}><option value="" disabled>Select source</option>{waterQualitySources.map((source) => <option key={source.id} value={source.id}>{source.name} · {source.sourceType.replaceAll('_', ' ')}{source.isVerified ? ' · source verified' : ''}</option>)}</select></label>
                  <label>pH<input type="number" step="0.1" required value={wqPh} onChange={(e) => setWqPh(e.target.value)} /></label>
                  <label>Dissolved oxygen (mg/L)<input type="number" step="0.1" required value={wqDo} onChange={(e) => setWqDo(e.target.value)} /></label>
                  <label>Turbidity (NTU)<input type="number" step="0.1" required value={wqTurbidity} onChange={(e) => setWqTurbidity(e.target.value)} /></label>
                </div>
                <div className="form-actions">
                  <span>Stored in PostgreSQL with spatial point.</span>
                  <button className="button-primary" type="submit"><Plus size={15} />Save sample</button>
                </div>
              </form>
            </section>
          )}
          {readingsList.length > 0 && (
            <section className="surface reports-card">
              <div className="card-head"><div><h3>Recorded samples</h3><p>Simulated vs. field/lab verified readings</p></div></div>
              <div className="table-scroll">
                <table>
                  <thead><tr><th>SAMPLE</th><th>LOCATION</th><th>SOURCE</th><th>STATUS</th><th></th></tr></thead>
                  <tbody>
                    {readingsList.map((rd: any) => (
                      <tr key={rd.id}>
                        <td><strong>{rd.sampleCode}</strong><br /><small>{new Date(rd.sampledAt).toLocaleDateString('en-IN')}</small></td>
                        <td className="location-cell">{rd.samplingLocation} · {rd.waterBodyName}</td>
                        <td>{rd.dataSourceName} · {rd.provenance?.replaceAll('_', ' ') ?? rd.dataSourceType}<br /><small>{rd.dataSourceVerified ? 'Source verified' : 'Source not verified'}</small></td>
                        <td><Status>{rd.isSimulated ? 'Simulated · review only' : rd.isVerified ? `Reviewed by ${rd.verifiedByName || 'Admin'}` : 'Awaiting review'}</Status>{rd.verifiedAt && <small>{new Date(rd.verifiedAt).toLocaleDateString('en-IN')}</small>}</td>
                        <td>
                          {isAdmin && !rd.isVerified && (
                            <button className="button-soft" onClick={() => waterQualityApi.verify(rd.id).then((res) => {
                              const upd = res.data?.data
                              setReadingsList((prev) => prev.map((x) => (x.id === upd.id ? upd : x)))
                              showToast(`Sample ${rd.sampleCode} verified`)
                            }).catch(() => showToast('Verification failed'))}>Verify</button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
          )}
        </div>
      ) : isHotspot ? (
        <div className="dashboard-grid hotspot-detail-grid">
          <div className="kpi-grid compact-kpis">
            {[
              ['Potential hotspots', hotspotStats ? String(hotspotStats.totalHotspots).padStart(2, '0') : '—'],
              ['High priority', hotspotStats ? String(hotspotStats.highPriority).padStart(2, '0') : '—'],
              ['Medium priority', hotspotStats ? String(hotspotStats.mediumPriority).padStart(2, '0') : '—'],
              ['Low priority', hotspotStats ? String(hotspotStats.lowPriority).padStart(2, '0') : '—'],
            ].map((x, i) => (
              <article className="kpi-card" key={x[0]}>
                <div className="kpi-top"><span>{x[0]}</span><span className={`priority priority-${i <= 1 ? 'high' : i === 2 ? 'medium' : 'low'}`}><i /></span></div>
                <div className="kpi-value">{x[1]}</div>
                <div className="kpi-foot">AI-RANKED SCORES</div>
              </article>
            ))}
          </div>
          <section className="surface hotspot-table">
            <div className="card-head"><div><h3>Inspection priority queue</h3><p>Priority score is a triage signal, not a pollution verdict.</p></div><button className="button-secondary" onClick={() => hotspotApi.recalculate().then((r) => { setHotspotsList(r.data?.data ?? []); showToast('Hotspot scores recalculated') }).catch(() => showToast('Admin role required to recalculate'))}><Filter size={15} />Recalculate</button></div>
            {hotspotsList.map((h: any, i: number) => (
              <div className="hotspot-row detail-hotspot" key={h.hotspotCode}>
                <div className={`hotspot-rank rank-${i + 1}`}>0{i + 1}</div>
                <div className="hotspot-info"><strong>{h.name}</strong><small>{h.hotspotCode} · {h.reportCount} community signals</small></div>
                <div className="hotspot-score"><strong>{h.priorityScore}</strong><small>{formatEnum(h.riskCategory)} priority</small></div>
                <button className="button-soft" onClick={() => {
                  if (!isAdmin) { showToast('Sign in as Admin to assign inspections'); return }
                  navigate('/app/inspections')
                }}>Assign inspection</button>
              </div>
            ))}
          </section>
          <aside className="surface explanation-card">
            <div className="explanation-icon"><Sparkles size={18} /></div>
            <h3>Why was this location flagged?</h3>
            <p>Signals combine to help field teams decide where to look next. They do not confirm a pollution event.</p>
            <ul>
              <li><Check size={14} />Repeated community reports</li>
              <li><Check size={14} />Reported issue severity</li>
              <li><Check size={14} />Proximity to mapped waterbody</li>
              <li><Check size={14} />Available water quality evidence</li>
              <li><Check size={14} />Time since first report</li>
            </ul>
            <div className="explain-disclaimer">Transparent weighted scoring (0–100). Scores do not prove pollution.</div>
          </aside>
        </div>
      ) : isAnalytics ? (
        <div className="dashboard-grid impact-grid">
          <div className="kpi-grid compact-kpis">
            {[
              ['Verified reports', analyticsData ? String(analyticsData.verifiedReports) : '—'],
              ['Issues resolved', analyticsData ? String(analyticsData.resolvedReports) : '—'],
              ['Completed inspections', analyticsData ? String(analyticsData.completedInspections) : '—'],
              ['Active actions', analyticsData ? String(analyticsData.activeActions) : '—'],
              ['Cleanup awaiting verification', analyticsData ? String(analyticsData.pendingCleanupContributions ?? 0) : '-'],
              ['Approved cleanups', analyticsData ? String(analyticsData.approvedCleanupContributions ?? 0) : '-'],
              ['Reward credits issued', analyticsData ? Number(analyticsData.rewardCreditsAwarded ?? 0).toLocaleString() : '-'],              ['Overdue inspections', analyticsData ? String(analyticsData.overdueInspections ?? 0) : '—'],
              ['Overdue actions', analyticsData ? String(analyticsData.overdueActions ?? 0) : '—'],
              ['Average resolution', analyticsData ? `${analyticsData.averageResolutionHours ?? 0} hrs` : '—'],
              ['Inspection completion', analyticsData ? `${analyticsData.inspectionCompletionRate ?? 0}%` : '—'],
              ['Action completion', analyticsData ? `${analyticsData.actionCompletionRate ?? 0}%` : '—'],
            ].map((x) => (
              <article className="kpi-card" key={x[0]}><div className="kpi-top"><span>{x[0]}</span><span className="kpi-icon mint"><TrendingUp size={17} /></span></div><div className="kpi-value">{x[1]}</div><div className="kpi-foot">OPERATIONAL METRIC</div></article>
            ))}
          </div>
          <div className="surface chart-card">
            <div className="card-head"><div><h3>Corrective actions over time</h3><p>Program activity · not environmental outcomes</p></div></div>
            <div className="chart-area tall-chart">
              <Suspense fallback={<div className="empty-state" role="status">Loading chart…</div>}><AnalyticsChart data={Array.isArray(analyticsData?.weeklyTrends) ? analyticsData.weeklyTrends : []} /></Suspense>
            </div>
          </div>
          <div className="surface reports-card">
            <div className="card-head"><div><h3>Officer workload</h3><p>Assigned inspections and actions by active Field Officer</p></div></div>
            {Array.isArray(analyticsData?.officerWorkload) && analyticsData.officerWorkload.length > 0
              ? <div className="table-scroll"><table><thead><tr><th>OFFICER</th><th>INSPECTIONS</th><th>ACTIONS</th><th>COMPLETION</th></tr></thead><tbody>{analyticsData.officerWorkload.map((officer: any) => {
                const inspectionRows = Object.entries(officer).filter(([key]) => key.startsWith('inspection_'))
                const actionRows = Object.entries(officer).filter(([key]) => key.startsWith('action_'))
                const inspections = inspectionRows.reduce((total, [, value]) => total + Number(value), 0)
                const actions = actionRows.reduce((total, [, value]) => total + Number(value), 0)
                const completed = Number(officer.inspection_COMPLETED || 0) + Number(officer.inspection_APPROVED || 0) + Number(officer.inspection_CLOSED || 0) + Number(officer.action_APPROVED || 0)
                const total = inspections + actions
                return <tr key={officer.officerId}><td>{officer.officerName}</td><td>{inspections}</td><td>{actions}</td><td>{total ? `${Math.round(completed * 100 / total)}%` : '—'}</td></tr>
              })}</tbody></table></div>
              : <div className="empty-state">No active Field Officer workload is available.</div>}
          </div>
          <div className="surface impact-note"><h3>Report severity</h3>{Object.entries(analyticsData?.reportsBySeverity || {}).map(([severity, count]) => <div key={severity} className="metric-row"><span>{formatEnum(severity)}</span><strong>{String(count)}</strong></div>)}</div>
          <div className="surface impact-note"><h3>Reports by waterbody</h3>{Object.entries(analyticsData?.reportsByWaterBody || {}).length
            ? Object.entries(analyticsData?.reportsByWaterBody || {}).map(([name, count]) => <div key={name} className="metric-row"><span>{name}</span><strong>{String(count)}</strong></div>)
            : <div className="empty-state">No operational report locations are linked to waterbodies.</div>}</div>
          <div className="surface impact-note"><h3>Waterbody risk distribution</h3>{Object.entries(analyticsData?.waterbodyRiskDistribution || {}).map(([risk, count]) => <div key={risk} className="metric-row"><span>{formatEnum(risk)}</span><strong>{String(count)}</strong></div>)}</div>
          <div className="surface impact-note"><div className="explanation-icon"><Activity size={18} /></div><h3>Impact with integrity</h3><p>We report verified operational activity separately from environmental outcomes. Pollution reduction is not claimed without supporting, verified evidence.</p><div className="metric-row"><span>Before / after samples</span><strong>Tracked per reading</strong></div></div>
        </div>
      ) : (
        <>
          {showNewInspection && isAdmin && (
            <section className="surface form-panel detail-panel">
              <div className="card-head"><div><h3>Assign new field inspection</h3><p>Dispatch a field officer to verify a report or waterbody</p></div><button className="more-button" onClick={() => setShowNewInspection(false)} aria-label="Close"><X size={17} /></button></div>
              <form onSubmit={handleCreateInspection}>
                <div className="form-grid">
                  <label>Field officer
                    <select required value={newInspOfficerId} onChange={(e) => setNewInspOfficerId(e.target.value)}>
                      <option value="" disabled>Select officer</option>
                      {officersList.map((o) => <option key={o.id} value={o.id}>{o.fullName} ({o.email})</option>)}
                    </select>
                  </label>
                  <label>Linked report (optional)
                    <select value={newInspReportId} onChange={(e) => setNewInspReportId(e.target.value)}>
                      <option value="">None</option>
                      {reportsList.map((rp) => <option key={rp.id} value={rp.id}>{rp.reportCode} · {rp.locationText}</option>)}
                    </select>
                  </label>
                  <label>Waterbody (optional)
                    <select value={newInspWaterBodyId} onChange={(e) => setNewInspWaterBodyId(e.target.value)}>
                      <option value="">Auto from report</option>
                      {waterBodies.map((wb) => <option key={wb.id} value={wb.id}>{wb.name}</option>)}
                    </select>
                  </label>
                  <label>Priority
                    <select value={newInspPriority} onChange={(e) => setNewInspPriority(e.target.value)}>
                      <option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option>
                    </select>
                  </label>
                  <label>Scheduled time<input type="datetime-local" value={newInspScheduledAt} onChange={(e) => setNewInspScheduledAt(e.target.value)} /></label>
                  <label>Deadline<input type="datetime-local" value={newInspDeadline} onChange={(e) => setNewInspDeadline(e.target.value)} /></label>
                  <label className="wide-field">Field instructions<textarea rows={2} value={newInspInstructions} onChange={(e) => setNewInspInstructions(e.target.value)} placeholder="Inspection objectives and safety notes" /></label>
                  <div className="wide-field"><div className="cleanup-label">Inspection site location</div><Suspense fallback={<div className="empty-state" role="status">Loading location map…</div>}><LocationPicker latitude={newInspectionLatitude} longitude={newInspectionLongitude} radiusKm={newInspectionNearbyRadius} onRadiusChange={setNewInspectionNearbyRadius} onSelect={(latitude, longitude) => { setNewInspectionLatitude(latitude); setNewInspectionLongitude(longitude); setNewInspectionLocationConfirmed(false) }} onConfirm={() => setNewInspectionLocationConfirmed(true)} /></Suspense></div>
                </div>
                <div className="form-actions">
                  <span>Officer receives an immediate notification.</span>
                  <button className="button-primary" type="submit"><Plus size={15} />Assign inspection</button>
                </div>
              </form>
            </section>
          )}

          {showNewAction && isAdmin && (
            <section className="surface form-panel detail-panel">
              <div className="card-head"><div><h3>Create corrective action</h3><p>Assign remediation work to a responsible team</p></div><button className="more-button" onClick={() => setShowNewAction(false)} aria-label="Close"><X size={17} /></button></div>
              <form onSubmit={handleCreateAction}>
                <div className="form-grid">
                  <label>Title<input required value={newActionTitle} onChange={(e) => setNewActionTitle(e.target.value)} placeholder="e.g. Seal storm drain bypass" /></label>
                  <label>Responsible team<input required value={newActionTeam} onChange={(e) => setNewActionTeam(e.target.value)} placeholder="e.g. BMC Sanitation Ward 12" /></label>
                  <label>Assigned Field Officer
                    <select required value={newActionOfficerId} onChange={(e) => setNewActionOfficerId(e.target.value)}>
                      <option value="">Choose officer</option>
                      {officersList.map((o) => <option key={o.id} value={o.id}>{o.fullName}</option>)}
                    </select>
                  </label>
                  <label>Due date<input type="datetime-local" value={newActionDueDate} onChange={(e) => setNewActionDueDate(e.target.value)} /></label>
                  <label>Linked report (optional)
                    <select value={newActionReportId} onChange={(e) => setNewActionReportId(e.target.value)}>
                      <option value="">None</option>
                      {reportsList.map((rp) => <option key={rp.id} value={rp.id}>{rp.reportCode} · {rp.locationText}</option>)}
                    </select>
                  </label>
                  <label>Linked inspection (optional)
                    <select value={newActionInspectionId} onChange={(e) => setNewActionInspectionId(e.target.value)}>
                      <option value="">None</option>
                      {inspectionsList.map((ins) => <option key={ins.id} value={ins.id}>{ins.inspectionCode} · {ins.waterBodyName || 'Field inspection'}</option>)}
                    </select>
                  </label>
                  <label>Priority
                    <select value={newActionPriority} onChange={(e) => setNewActionPriority(e.target.value)}>
                      <option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option>
                    </select>
                  </label>
                  <label className="wide-field">Description<textarea required rows={3} value={newActionDesc} onChange={(e) => setNewActionDesc(e.target.value)} placeholder="Remediation steps required…" /></label>
                </div>
                <div className="form-actions">
                  <span>Action starts in Pending status.</span>
                  <button className="button-primary" type="submit"><Plus size={15} />Create action</button>
                </div>
              </form>
            </section>
          )}

          {selectedReport && (
            <section className="surface detail-panel">
              <div className="card-head">
                <div><h3>{selectedReport.reportCode} · {formatEnum(selectedReport.category)}</h3><p>{selectedReport.locationText} · Reported by {selectedReport.reporterName}</p></div>
                <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}><Status>{formatEnum(selectedReport.status)}</Status><button className="more-button" onClick={() => setSelectedReport(null)} aria-label="Close"><X size={17} /></button></div>
              </div>
              <p className="detail-description">{selectedReport.description}</p>
              {!isStaff && selectedReport.status === 'RESOLVED' && <div className="cleanup-alert success" role="status">Pollution Issue Resolved Successfully</div>}
              {selectedReport.isIllustrative && <div className="demo-banner"><span>Illustrative demonstration record — not a citizen-submitted complaint.</span></div>}
              <div className="report-detail-grid">
                <div><span>Reported location</span><strong>{selectedReport.locationText}</strong><small>{selectedReport.latitude != null && selectedReport.longitude != null ? `${selectedReport.latitude.toFixed(6)}, ${selectedReport.longitude.toFixed(6)}` : 'Coordinates not provided'}</small></div>
                <div><span>Category · Severity</span><strong>{formatEnum(selectedReport.category)} · {formatEnum(selectedReport.severity)}</strong></div>
                <div><span>Submitted</span><strong>{new Date(selectedReport.createdAt).toLocaleString('en-IN')}</strong></div>
                <div><span>Assigned field officer</span><strong>{selectedReport.assignedOfficerName || 'Unassigned'}</strong></div>
                {isStaff && <div><span>Citizen</span><strong>{selectedReport.reporterName || 'Unavailable'}</strong><small>Reporter details shown according to existing staff access.</small></div>}
              </div>
              {selectedReport.resolutionSummary && <div className="surface impact-note"><strong>Resolution recommendation</strong><p>{selectedReport.resolutionSummary}</p><small>{selectedReport.resolutionRequestedByName ? `Submitted by ${selectedReport.resolutionRequestedByName}` : ''}{selectedReport.resolutionRequestedAt ? ` · ${new Date(selectedReport.resolutionRequestedAt).toLocaleString('en-IN')}` : ''}</small></div>}
              {selectedReport.resolutionReviewStatus && <div className="cleanup-alert" role="status">Resolution review: {formatEnum(selectedReport.resolutionReviewStatus)}{selectedReport.resolutionReviewNotes ? ` · ${selectedReport.resolutionReviewNotes}` : ''}</div>}
              {selectedReport.latitude != null && selectedReport.longitude != null && <Suspense fallback={<div className="empty-state">Loading report map…</div>}><LocationPreview latitude={Number(selectedReport.latitude)} longitude={Number(selectedReport.longitude)} /></Suspense>}
              {reportHistoryLoading && <div className="empty-state" role="status">Loading report details and status history…</div>}
              {reportHistoryError && <div className="empty-state" role="alert">{reportHistoryError}</div>}
              <ProtectedEvidenceStrip items={selectedReport.images || []} />
              {isStaff && (
                <div className="detail-controls">
                  <div className="form-grid">
                    {isAdmin && <label>Assign field officer
                      <select value={assignOfficerId} onChange={(e) => setAssignOfficerId(e.target.value)}>
                        <option value="">Unassigned</option>
                        {officersList.map((o) => <option key={o.id} value={o.id}>{o.fullName}</option>)}
                      </select>
                    </label>}
                    {isAdmin && selectedReport.status === 'INSPECTION_ASSIGNED' && <button type="button" className="button-secondary" disabled={reportActionPending || !assignOfficerId || Number(assignOfficerId) === Number(selectedReport.assignedOfficerId)} onClick={() => handleUpdateReportStatus('INSPECTION_ASSIGNED')}>Save reassignment</button>}
                    <label>Remarks<input value={statusRemarks} onChange={(e) => setStatusRemarks(e.target.value)} placeholder="Optional review note…" /></label>
                    {isAdmin && <label className="wide-field">Rejection reason (if rejecting)<input value={rejectionReason} onChange={(e) => setRejectionReason(e.target.value)} placeholder="Reason for rejection" /></label>}
                  </div>
                  <div className="action-btn-row">
                    {isAdmin && selectedReport.status === 'SUBMITTED' && <button type="button" className="button-secondary" disabled={reportActionPending} onClick={() => handleUpdateReportStatus('PENDING_REVIEW')}>Queue for review</button>}
                    {isAdmin && selectedReport.status === 'PENDING_REVIEW' && <button type="button" className="button-primary" disabled={reportActionPending} onClick={() => handleUpdateReportStatus('VERIFIED')}>Verify report</button>}
                    {isAdmin && selectedReport.status === 'PENDING_REVIEW' && <button type="button" className="button-secondary" disabled={reportActionPending} onClick={() => handleUpdateReportStatus('REJECTED')}>Reject</button>}
                    {isAdmin && selectedReport.status === 'VERIFIED' && <button type="button" className="button-secondary" disabled={reportActionPending || !assignOfficerId} onClick={() => handleUpdateReportStatus('INSPECTION_ASSIGNED')}>Assign inspection</button>}
                    {isAdmin && selectedReport.status === 'ACTION_IN_PROGRESS' && selectedReport.resolutionReviewStatus === 'REQUESTED' && <>
                      <label className="wide-field">Resolution review notes (required to return for follow-up)<textarea rows={2} minLength={5} value={resolutionReviewNotes} onChange={(event) => setResolutionReviewNotes(event.target.value)} /></label>
                      <button type="button" className="button-secondary" disabled={resolutionPending || !resolutionReviewNotes.trim()} onClick={() => void rejectIssueResolution()}>{resolutionPending ? 'Saving…' : 'Return for follow-up'}</button>
                      <button type="button" className="button-primary" disabled={resolutionPending || !resolutionSummary.trim()} onClick={() => void approveIssueResolution()}>{resolutionPending ? 'Approving…' : 'Approve resolution · Mark Issue as Resolved'}</button>
                    </>}
                    {isAdmin && selectedReport.status === 'ACTION_IN_PROGRESS' && selectedReport.resolutionReviewStatus !== 'REQUESTED' && <span>Awaiting the assigned Field Officer’s resolution recommendation.</span>}
                  </div>
                </div>
              )}
              {reportHistory.length > 0 && (
                <div className="history-list">
                  <strong>Status timeline</strong>
                  {reportHistory.map((h: any) => (
                    <div key={h.id} className="history-item">
                      <span>{h.fromStatus ? `${formatEnum(h.fromStatus)} → ` : ''}{formatEnum(h.toStatus)}</span>
                      <small>{h.changedByName || 'System'} · {new Date(h.createdAt).toLocaleString('en-IN')}{h.remarks ? ` · ${h.remarks}` : ''}</small>
                    </div>
                  ))}
                </div>
              )}
              {(reportRelatedInspections.length > 0 || reportRelatedActions.length > 0) && <div className="report-related-activity">
                <strong>Related field activity</strong>
                {reportRelatedInspections.map((item: any) => <div key={`inspection-${item.id}`}><span>Inspection · {item.inspectionCode || `#${item.id}`}</span><small>{formatEnum(item.status)} · {item.assignedOfficerName || 'Unassigned'}{item.findings ? ` · ${item.findings}` : ''}</small><button type="button" className="speech-text-action" onClick={() => void openInspectionDetail(item)}>View inspection</button></div>)}
                {reportRelatedActions.map((item: any) => <div key={`action-${item.id}`}><span>Corrective action · {item.actionCode || `#${item.id}`}</span><small>{formatEnum(item.status)} · {item.title || item.description}</small><button type="button" className="speech-text-action" onClick={() => openRelatedAction(item)}>Track corrective action</button></div>)}
              </div>}
            </section>
          )}

          {selectedInspection && (
            <section className="surface detail-panel" ref={selectedInspectionPanel} tabIndex={-1} aria-label="Inspection workflow details">
              <div className="card-head">
                <div><h3>{selectedInspection.inspectionCode} · {selectedInspection.waterBodyName || 'Field inspection'}</h3><p>Assigned to {selectedInspection.assignedOfficerName} · {selectedInspection.reportCode || 'Direct inspection'}</p></div>
                <button className="more-button" onClick={closeInspectionDetail} aria-label="Close inspection details"><X size={17} /></button>
              </div>
              <div className="inspection-workflow-steps" aria-label="Inspection workflow progress">
                {[
                  ['Inspection Assigned', true], ['Inspection Started', Boolean(selectedInspection.startedAt)],
                  ['Findings Submitted', ['READY_FOR_REVIEW','COMPLETED','APPROVED','CLOSED'].includes(selectedInspection.status)], ['Inspection Approved', ['APPROVED','CLOSED'].includes(selectedInspection.status)],
                  ...(selectedInspection.correctiveActionRequired ? [['Corrective Action', inspectionActions.some((action) => action.status === 'APPROVED')]] : []),
                  ['Resolution Requested', Boolean(selectedInspection.resolutionRequestedAt)], ['Issue Resolved', selectedInspection.reportStatus === 'RESOLVED'],
                ].map(([label, complete]: any, index) => <span key={label} className={complete ? 'workflow-step complete' : 'workflow-step'}><i>{complete ? '✓' : index + 1}</i>{label}</span>)}
              </div>
              {inspectionSaveError && <div className="cleanup-alert error" role="alert">{inspectionSaveError}</div>}
              <p className="detail-description">{selectedInspection.instructions || 'No special instructions were supplied.'} · Scheduled {selectedInspection.scheduledAt ? new Date(selectedInspection.scheduledAt).toLocaleString('en-IN') : 'not set'} · Deadline {selectedInspection.deadline ? new Date(selectedInspection.deadline).toLocaleString('en-IN') : 'not set'} · Location {selectedInspection.latitude != null && selectedInspection.longitude != null ? <><a href={`https://www.openstreetmap.org/?mlat=${selectedInspection.latitude}&mlon=${selectedInspection.longitude}#map=16/${selectedInspection.latitude}/${selectedInspection.longitude}`} target="_blank" rel="noreferrer">Open assigned coordinates</a> ({selectedInspection.latitude}, {selectedInspection.longitude})</> : 'not provided'}</p>
              <ProtectedEvidenceStrip items={inspectionEvidence || []} />
              {isStaff && (isAdmin || ['ASSIGNED','IN_PROGRESS','INFO_REQUESTED'].includes(selectedInspection.status)) && (
                <form onSubmit={handleUpdateInspection} className="detail-controls">
                  {(isAdmin || selectedInspection.status !== 'ASSIGNED') && <div className="form-grid">
                    {isAdmin && <label>Status
                      <select value={inspStatus} onChange={(e) => setInspStatus(e.target.value)}>
                        <option value="">Keep current status</option>
                        {isAdmin && selectedInspection.status === 'ASSIGNED' && <option value="CANCELLED">Cancel inspection</option>}
                        {isAdmin && selectedInspection.status === 'IN_PROGRESS' && <option value="CANCELLED">Cancel inspection</option>}
                        {isAdmin && ['READY_FOR_REVIEW','COMPLETED'].includes(selectedInspection.status) && <><option value="INFO_REQUESTED">Request more information</option><option value="APPROVED">Approve findings</option></>}
                        {isAdmin && selectedInspection.status === 'APPROVED' && <option value="CLOSED">Close inspection</option>}
                        {!isAdmin && selectedInspection.status === 'ASSIGNED' && <option value="IN_PROGRESS">Start inspection</option>}
                        {!isAdmin && selectedInspection.status === 'IN_PROGRESS' && <option value="READY_FOR_REVIEW">Submit findings for review</option>}
                        {!isAdmin && selectedInspection.status === 'INFO_REQUESTED' && <option value="IN_PROGRESS">Resume requested work</option>}
                      </select>
                    </label>}
                    {isAdmin && <label>Reassign officer<select value={newInspOfficerId} onChange={(e) => setNewInspOfficerId(e.target.value)}>{officersList.map((o) => <option key={o.id} value={o.id}>{o.fullName}</option>)}</select></label>}
                    {isAdmin && <label>Reschedule<input type="datetime-local" value={newInspScheduledAt} onChange={(e) => setNewInspScheduledAt(e.target.value)} /></label>}
                    {isAdmin && <label>Deadline<input type="datetime-local" value={newInspDeadline} onChange={(e) => setNewInspDeadline(e.target.value)} /></label>}
                    {isAdmin && <label>Priority<select value={inspectionPriority} onChange={(e) => setInspectionPriority(e.target.value)}><option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option></select></label>}
                    {isAdmin && <label className="wide-field">Instructions<textarea rows={2} value={inspectionInstructions} onChange={(e) => setInspectionInstructions(e.target.value)} /></label>}
                    <div className="wide-field"><MediaCapture label="Inspection evidence · up to 5 images or videos" files={evidenceFiles} onChange={setEvidenceFiles} allowVideo maxFiles={5} /></div>
                    <div className="wide-field"><div className="cleanup-label">Inspection location</div><Suspense fallback={<div className="empty-state" role="status">Loading location map…</div>}><LocationPicker latitude={inspectionLatitude} longitude={inspectionLongitude} radiusKm={inspectionNearbyRadius} onRadiusChange={setInspectionNearbyRadius} onSelect={(latitude, longitude) => { setInspectionLatitude(latitude); setInspectionLongitude(longitude); setInspectionLocationChanged(true); setInspectionLocationConfirmed(false) }} onConfirm={() => { if (inspectionLatitude !== null && inspectionLongitude !== null) setInspectionLocationConfirmed(true) }} /></Suspense></div>
                    {!isAdmin && <label>Inspection date &amp; time<input type="datetime-local" value={inspInspectionAt} onChange={(e) => setInspInspectionAt(e.target.value)} /></label>}
                    {!isAdmin && <label>Observed severity<select required value={inspObservedSeverity} onChange={(e) => setInspObservedSeverity(e.target.value)}><option value="">Choose severity</option>{['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((value) => <option key={value} value={value}>{formatEnum(value)}</option>)}</select></label>}
                    <label className="wide-field">Observed pollution condition &amp; findings<textarea required minLength={10} rows={3} value={inspFindings} onChange={(e) => setInspFindings(e.target.value)} placeholder="Describe the observed pollution condition and field findings…" /></label>
                    <label className="wide-field">Additional observations<textarea rows={2} value={inspAdditionalObservations} onChange={(e) => setInspAdditionalObservations(e.target.value)} placeholder="Other observations, context or access notes…" /></label>
                    <label className="wide-field">Recommended action<textarea rows={2} value={inspRecAction} onChange={(e) => setInspRecAction(e.target.value)} placeholder="Suggested remediation…" /></label>
                    {!isAdmin && <label>Corrective action required?<select required value={inspActionRequired} onChange={(e) => setInspActionRequired(e.target.value)}><option value="">Choose yes or no</option><option value="true">Yes, work is required</option><option value="false">No, issue was addressed / no work needed</option></select></label>}
                    {!isAdmin && inspActionRequired === 'false' && <label className="wide-field">Why is no corrective action needed?<textarea required minLength={10} rows={2} value={inspResolutionJustification} onChange={(e) => setInspResolutionJustification(e.target.value)} placeholder="Explain the confirmed final condition…" /></label>}
                    {isAdmin && <label className="wide-field">Review notes / information requested<textarea rows={2} value={inspReviewNotes} onChange={(e) => setInspReviewNotes(e.target.value)} placeholder="Authority review notes" /></label>}
                  </div>}
                  <div className="form-actions">
                    <span>Findings are saved separately from final issue resolution.</span>
                    {!isAdmin && selectedInspection.status === 'ASSIGNED' && <button type="button" className="button-secondary" disabled={inspectionSaving} onClick={() => void saveInspection('IN_PROGRESS')}>Start Inspection</button>}
                    {!isAdmin && selectedInspection.status === 'INFO_REQUESTED' && <button type="button" className="button-secondary" disabled={inspectionSaving} onClick={() => void saveInspection('IN_PROGRESS')}>Resume Inspection</button>}
                    {!isAdmin && selectedInspection.status !== 'ASSIGNED' && <button type="submit" className="button-secondary" disabled={inspectionSaving}>{inspectionSaving ? 'Saving…' : 'Save Inspection Findings'}</button>}
                    {!isAdmin && selectedInspection.status === 'IN_PROGRESS' && <button type="button" className="button-primary" disabled={inspectionSaving || !inspFindings.trim() || !inspObservedSeverity || inspActionRequired === '' || (inspActionRequired === 'false' && !inspResolutionJustification.trim()) || (inspActionRequired === 'true' && !inspRecAction.trim()) || (inspectionEvidence.length === 0 && evidenceFiles.length === 0)} onClick={() => void saveInspection('READY_FOR_REVIEW')}>{inspectionSaving ? 'Submitting…' : 'Complete Inspection'}</button>}
                    {isAdmin && <button className="button-primary" type="submit" disabled={inspectionSaving}>{inspectionSaving ? 'Saving…' : 'Save inspection review'}</button>}
                  </div>
                </form>
              )}
              {selectedInspection.reportId && <div className="report-related-activity"><strong>Pollution report #{selectedInspection.reportId} · {selectedInspection.reportCode}</strong>
                <p>{selectedInspection.reportDescription || 'Report description unavailable'} · {selectedInspection.reportLocationText || 'Location not provided'}</p>
                <div className="metric-row"><span>Category</span><strong>{selectedInspection.reportCategory ? formatEnum(selectedInspection.reportCategory) : '—'}</strong></div>
                <div className="metric-row"><span>Reported severity</span><strong>{selectedInspection.reportSeverity ? formatEnum(selectedInspection.reportSeverity) : '—'}</strong></div>
                <div className="metric-row"><span>Inspection started</span><strong>{selectedInspection.startedAt ? new Date(selectedInspection.startedAt).toLocaleString('en-IN') : 'Not started'}</strong></div>
                <div className="metric-row"><span>Inspection progress</span><strong>{selectedInspection.status === 'ASSIGNED' ? 'Assignment received' : selectedInspection.status === 'IN_PROGRESS' ? 'Inspection in progress' : selectedInspection.status === 'READY_FOR_REVIEW' ? 'Findings submitted · awaiting Admin review' : formatEnum(selectedInspection.status)}</strong></div>
                <div className="metric-row"><span>Pollution report status</span><strong>{selectedInspection.reportStatus ? formatEnum(selectedInspection.reportStatus) : 'No linked report'}</strong></div>
                {inspectionActions.map((action) => <div key={action.id}><span>Corrective action #{action.id} · {action.title}</span><small>{action.description} · {formatEnum(action.status)} · Deadline {action.dueDate ? new Date(action.dueDate).toLocaleString('en-IN') : 'not set'}</small><button type="button" className="speech-text-action" onClick={() => openRelatedAction(action)}>Open corrective action</button></div>)}
              </div>}
              {!isAdmin && selectedInspection.reportId && selectedInspection.resolutionReviewStatus === 'REQUESTED' && <div className="cleanup-alert" role="status">Awaiting resolution review. The pollution report remains {formatEnum(selectedInspection.reportStatus || 'ACTION_IN_PROGRESS')} until Admin approval.</div>}
              {!isAdmin && selectedInspection.reportId && selectedInspection.resolutionReviewStatus === 'REJECTED' && <div className="cleanup-alert error" role="status">Resolution returned for follow-up{selectedInspection.resolutionReviewNotes ? `: ${selectedInspection.resolutionReviewNotes}` : '.'}</div>}
              {!isAdmin && selectedInspection.reportId && selectedInspection.reportStatus === 'RESOLVED' && <div className="cleanup-alert" role="status">Resolution approved · this issue is resolved.</div>}
              {!isAdmin && selectedInspection.reportId && selectedInspection.status === 'APPROVED' && ['','REJECTED'].includes(selectedInspection.resolutionReviewStatus || '') && selectedInspection.reportStatus !== 'RESOLVED' && <div className="detail-controls">
                <label>Resolution summary<textarea minLength={10} required value={resolutionSummary} onChange={(event) => setResolutionSummary(event.target.value)} placeholder="Summarize verified work and the final condition at the reported location." rows={3} /></label>
                {selectedInspection.correctiveActionRequired && !inspectionActions.some((action) => action.status === 'APPROVED') && <p className="workflow-explanation">Complete and receive Admin approval for the required corrective action before requesting resolution.</p>}
                <button type="button" className="button-primary" disabled={resolutionPending || !resolutionSummary.trim() || Boolean(selectedInspection.correctiveActionRequired && (!inspectionActions.length || inspectionActions.some((action) => action.status !== 'APPROVED')))} onClick={() => void submitResolutionRequest()}>{resolutionPending ? 'Submitting…' : 'Request Issue Resolution'}</button>
              </div>}
              {!isAdmin && selectedInspection.reportId && selectedInspection.status !== 'APPROVED' && selectedInspection.resolutionReviewStatus !== 'REQUESTED' && selectedInspection.reportStatus !== 'RESOLVED' && <p className="workflow-explanation">Issue resolution becomes available after Admin approves the submitted inspection findings{selectedInspection.correctiveActionRequired ? ' and any required corrective action' : ''}.</p>}
            </section>
          )}

          {selectedAction && (
            <section className="surface detail-panel">
              <div className="card-head">
                <div><h3>{selectedAction.actionCode} · {selectedAction.title}</h3><p>Team: {selectedAction.responsibleTeam} · {selectedAction.reportCode || 'General'}</p></div>
                <button className="more-button" onClick={() => setSelectedAction(null)} aria-label="Close"><X size={17} /></button>
              </div>
              <p className="detail-description">{selectedAction.description}</p>
              <p className="detail-description">Assigned to {selectedAction.assignedOfficerName || 'Unassigned'} · Due {selectedAction.dueDate ? new Date(selectedAction.dueDate).toLocaleString('en-IN') : 'not set'}</p>
              {selectedActionLocation?.latitude != null && selectedActionLocation?.longitude != null && <p className="detail-description">Linked work location: <a href={`https://www.openstreetmap.org/?mlat=${selectedActionLocation.latitude}&mlon=${selectedActionLocation.longitude}#map=16/${selectedActionLocation.latitude}/${selectedActionLocation.longitude}`} target="_blank" rel="noreferrer">Open map</a> ({selectedActionLocation.latitude.toFixed(6)}, {selectedActionLocation.longitude.toFixed(6)})</p>}
              <ProtectedEvidenceStrip items={actionEvidence || []} />
              {isStaff && (
                <div className="detail-controls">
                  <div className="form-grid">
                    <label className="wide-field">Completion notes<input value={actionNotes} onChange={(e) => setActionNotes(e.target.value)} placeholder="Summary of completed work…" /></label>
                    <div className="wide-field"><MediaCapture label="Corrective-action evidence · up to 5 images or videos" files={actionEvidenceFiles} onChange={setActionEvidenceFiles} allowVideo maxFiles={5} /></div>
                    {!isAdmin && selectedAction.status === 'IN_PROGRESS' && <label className="wide-field"><input type="checkbox" checked={actionLocationConfirmed} onChange={(event) => setActionLocationConfirmed(event.target.checked)} /> I confirm the corrective work was completed at the linked report / inspection location.</label>}
                    <button type="button" className="button-secondary" disabled={!actionEvidenceFiles.length} onClick={handleActionEvidenceUpload}>Upload evidence</button>
                    {isAdmin && <><label>Assigned officer<select value={actionAssignedOfficerId} onChange={(e) => setActionAssignedOfficerId(e.target.value)}>{officersList.map((o) => <option key={o.id} value={o.id}>{o.fullName}</option>)}</select></label><label>Due date<input type="datetime-local" value={actionDueDate} onChange={(e) => setActionDueDate(e.target.value)} /></label><button type="button" className="button-secondary" onClick={saveActionAssignment}>Save assignment</button></>}
                    {!isAdmin && <><label>Requested extension<input type="datetime-local" value={extensionDate} onChange={(e) => setExtensionDate(e.target.value)} /></label><label className="wide-field">Extension reason<input value={extensionReason} onChange={(e) => setExtensionReason(e.target.value)} /></label><button type="button" className="button-secondary" onClick={submitExtensionRequest}>Request extension</button></>}
                    {isAdmin && <label className="wide-field">Review notes<textarea rows={2} value={actionReviewNotes} onChange={(e) => setActionReviewNotes(e.target.value)} placeholder="Required when approving or requesting changes" /></label>}
                  </div>
                  <div className="action-btn-row">
                    {!isAdmin && selectedAction.status === 'PENDING' && <button type="button" className="button-soft" onClick={() => handleUpdateAction('IN_PROGRESS')}>Start work</button>}
                    {!isAdmin && selectedAction.status === 'IN_PROGRESS' && <button type="button" className="button-secondary" onClick={() => handleUpdateAction('COMPLETED')}>Submit completion</button>}
                    {!isAdmin && ['INFO_REQUESTED','REJECTED'].includes(selectedAction.status) && <button type="button" className="button-soft" onClick={() => handleUpdateAction('IN_PROGRESS')}>Resume work</button>}
                    {isAdmin && selectedAction.status === 'COMPLETED' && <><button type="button" className="button-secondary" onClick={() => handleUpdateAction('INFO_REQUESTED')}>Request changes</button><button type="button" className="button-soft" onClick={() => handleUpdateAction('REJECTED')}>Reject completion</button><button type="button" className="button-primary" onClick={() => handleUpdateAction('APPROVED')}>Approve completion</button></>}
                  </div>
                </div>
              )}
            </section>
          )}

          {selectedUser && isAdmin && (
            <section className="surface detail-panel">
              <div className="card-head">
                <div><h3>{selectedUser.fullName}</h3><p>{selectedUser.email} · {selectedUser.phone || 'No phone'}</p></div>
                <button className="more-button" onClick={() => setSelectedUser(null)} aria-label="Close"><X size={17} /></button>
              </div>
              <div className="action-btn-row">
                {(['CITIZEN', 'FIELD_OFFICER', 'ADMIN'] as const).map((roleOption) => (
                  <button key={roleOption} type="button" className={selectedUser.role === roleOption ? 'button-primary' : 'button-secondary'} onClick={() => {
                    userApi.updateRole(selectedUser.id, { role: roleOption }).then((res) => {
                      const upd = res.data?.data
                      setSelectedUser(upd)
                      setUsersList((prev) => prev.map((u) => (u.id === upd.id ? upd : u)))
                      showToast(`Role updated to ${formatEnum(roleOption)}`)
                    }).catch((error) => showToast(apiErrorMessage(error, 'Unable to update user role.')))
                  }}>Set {formatEnum(roleOption)}</button>
                ))}
                <button type="button" className="button-soft" onClick={() => {
                  userApi.updateStatus(selectedUser.id, { active: !selectedUser.active }).then((res) => {
                    const upd = res.data?.data
                    setSelectedUser(upd)
                    setUsersList((prev) => prev.map((u) => (u.id === upd.id ? upd : u)))
                    showToast(`User ${upd.active ? 'activated' : 'deactivated'}`)
                  }).catch((error) => showToast(apiErrorMessage(error, 'Unable to update user status.')))
                }}>{selectedUser.active ? 'Deactivate user' : 'Activate user'}</button>
              </div>
            </section>
          )}

          {slug === 'reports' && isAdmin && <section className="report-summary-section" aria-label="Report overview">
            {reportSummaryError && <div className="empty-state" role="alert">{reportSummaryError} <button className="button-secondary" onClick={() => setReportSummaryRetry((value) => value + 1)}>Retry</button></div>}
            <div className="report-summary-grid">
              {([['Total Reports', 'total'], ['Pending Reports', 'pending'], ['Under Inspection', 'inspection'], ['In Progress', 'inProgress'], ['Resolved Reports', 'resolved'], ['High-Priority Reports', 'highPriority']] as const).map(([label, key]) => <div className="surface report-summary-card" key={key}><span>{label}</span><strong>{reportSummaryLoading ? '…' : reportSummary ? reportSummary[key] : '—'}</strong></div>)}
            </div>
          </section>}
          <div className="dashboard-grid lower-row">
            {slug === 'reports' && (
              <section className="surface form-panel detail-panel report-filters" style={{ gridColumn: '1 / -1' }}>
                <div className="card-head"><div><h3>{isAdmin ? 'All citizen reports' : userRole === 'FIELD_OFFICER' ? 'Reports assigned to your work' : 'My reports'}</h3><p>Filters apply to persisted reports returned by the API.</p></div></div>
                <div className="form-grid">
                  <label className="wide-field">Search reports<input type="search" value={reportSearchInput} onChange={(e) => setReportSearchInput(e.target.value)} placeholder="Report ID, location or description" /></label>
                  <label>Status<select value={reportStatusFilter} onChange={(e) => { setReportsPage(0); setReportStatusFilter(e.target.value) }}><option value="">All statuses</option>{['SUBMITTED','PENDING_REVIEW','VERIFIED','REJECTED','INSPECTION_ASSIGNED','ACTION_IN_PROGRESS','RESOLVED'].map((x) => <option key={x} value={x}>{formatEnum(x)}</option>)}</select></label>
                  <label>Category<select value={reportCategoryFilter} onChange={(e) => { setReportsPage(0); setReportCategoryFilter(e.target.value) }}><option value="">All categories</option>{Object.values(categoryToEnum).map((x) => <option key={x} value={x}>{formatEnum(x)}</option>)}</select></label>
                  <label>Severity<select value={reportSeverityFilter} onChange={(e) => { setReportsPage(0); setReportSeverityFilter(e.target.value) }}><option value="">All severity</option>{['LOW','MEDIUM','HIGH','CRITICAL'].map((x) => <option key={x} value={x}>{formatEnum(x)}</option>)}</select></label>
                  <label>From date<input type="date" value={reportFromDate} onChange={(e) => { setReportsPage(0); setReportFromDate(e.target.value) }} /></label>
                  <label>To date<input type="date" value={reportToDate} onChange={(e) => { setReportsPage(0); setReportToDate(e.target.value) }} /></label>
                  <label>Sort by<select value={reportSort} onChange={(e) => { setReportsPage(0); setReportSort(e.target.value) }}><option value="newest">Newest</option><option value="oldest">Oldest</option><option value="priority">Highest priority</option></select></label>
                </div>
              </section>
            )}
            <section className="surface reports-card">
              <div className="card-head"><div><h3>{heading} queue</h3><p>Database records · click a row to manage</p></div>
                {slug === 'users' && <button className="button-secondary" onClick={() => { setUsersError(''); setUsersLoading(true); userApi.list({ size: 25, page: usersPage, ...(usersRoleFilter ? { role: usersRoleFilter } : {}), ...(usersSearch.trim() ? { search: usersSearch.trim() } : {}) }).then((res) => { const page = res.data?.data; if (!Array.isArray(page?.content)) throw new Error('Unexpected user response'); setUsersList(page.content); setUsersTotal(page.totalElements ?? page.content.length) }).catch((error) => setUsersError(apiErrorMessage(error, 'Unable to load users.'))).finally(() => setUsersLoading(false)) }}>Retry / refresh</button>}
                {slug === 'notifications' && <button className="button-secondary" onClick={() => notificationApi.markAllRead().then(() => { setNotificationsList((prev) => prev.map((n) => ({ ...n, isRead: true }))); showToast('All notifications marked as read') }).catch((error) => showToast(apiErrorMessage(error, 'Unable to mark notifications read.')))}>Mark all read</button>}
                {slug === 'reports' && userRole === 'CITIZEN' && <button className="button-secondary" onClick={handleCreateButton}><Plus size={15} />Create new</button>}
                {(slug === 'inspections' || slug === 'history' || slug === 'actions') && isAdmin && <button className="button-secondary" onClick={handleCreateButton}><Plus size={15} />Create new</button>}
              </div>
              {slug === 'users' && <div className="table-tools">
                <label className="table-search"><Search size={15} /><input value={usersSearchInput} onChange={(e) => setUsersSearchInput(e.target.value)} placeholder="Search users by name or email" /></label>
                <label>Role <select value={usersRoleFilter} onChange={(e) => { setUsersPage(0); setUsersRoleFilter(e.target.value) }}><option value="">All roles</option><option value="ADMIN">Admin</option><option value="CITIZEN">Citizen</option><option value="FIELD_OFFICER">Field officer</option></select></label>
              </div>}
              {slug === 'inspections' && <div className="table-tools" aria-label="Inspection filters">
                <label>Assigned inspections <select value={inspectionFilter} onChange={(event) => setInspectionFilter(event.target.value)}><option value="ALL">All Assigned</option><option value="PENDING">Pending</option><option value="IN_PROGRESS">In Progress</option><option value="COMPLETED">Completed</option><option value="OVERDUE">Overdue</option></select></label>
                <span>{filteredInspections.length} inspection(s) on this page</span>
              </div>}
              <div className="table-scroll">
                <table>
                  <thead><tr>{slug === 'reports' ? <>
                    <th>REPORT</th><th>CATEGORY</th><th>ISSUE</th><th>LOCATION</th><th>SEVERITY</th><th>SUBMITTED</th><th>STATUS</th>{isAdmin && <th>OFFICER</th>}<th>ACTION</th>
                  </> : slug === 'inspections' ? <>
                    <th>INSPECTION / REPORT</th><th>POLLUTION / DESCRIPTION</th><th>LOCATION</th><th>SEVERITY</th><th>ASSIGNED / DEADLINE</th><th>STATUS</th><th>ACTION</th>
                  </> : <>
                    <th>RECORD</th><th>LOCATION</th><th>STATUS</th><th>PRIORITY</th><th></th>
                  </>}</tr></thead>
                  <tbody>
                    {tableRows.map((r: any) => (
                      <tr key={r.id} onClick={() => handleRowOpen(r)} style={{ cursor: 'pointer' }}>
                        {slug === 'reports' ? <>
                          <td><strong>{r.raw.reportCode}</strong><small className="table-subline">#{r.raw.id}</small></td>
                          <td>{formatEnum(r.raw.category)}</td>
                          <td className="report-issue-cell">{r.raw.description}</td>
                          <td className="location-cell">{r.raw.locationText}</td>
                          <td><span className={`priority priority-${String(r.raw.severity).toLowerCase()}`}><i />{formatEnum(r.raw.severity)}</span></td>
                          <td>{new Date(r.raw.createdAt).toLocaleDateString('en-IN')}</td>
                          <td><Status>{formatEnum(r.raw.status)}</Status></td>
                          {isAdmin && <td>{r.raw.assignedOfficerName || 'Unassigned'}</td>}
                          <td><button className="button-secondary report-view-action" onClick={(e) => { e.stopPropagation(); handleRowOpen(r) }}>View details <ChevronRight size={14} /></button></td>
                        </> : slug === 'inspections' ? <>
                          <td><strong>{r.raw.inspectionCode}</strong><small className="table-subline">Report {r.raw.reportCode ? `${r.raw.reportCode} · #${r.raw.reportId}` : 'not linked'}</small></td>
                          <td>{r.type}<small className="table-subline">{r.raw.reportDescription || 'Direct waterbody inspection'}</small></td>
                          <td className="location-cell">{r.raw.reportLocationText || r.raw.waterBodyName || 'Field location'}</td>
                          <td>{r.priority}</td>
                          <td>{new Date(r.raw.assignmentDate || r.raw.createdAt).toLocaleDateString('en-IN')}<small className="table-subline">Due {r.raw.deadline ? new Date(r.raw.deadline).toLocaleDateString('en-IN') : 'not set'}</small></td>
                          <td><Status>{r.status}</Status></td>
                          <td><button className="button-secondary report-view-action" onClick={(e) => { e.stopPropagation(); handleRowOpen(r) }}>{isAdmin ? 'Review' : 'Open inspection'} <ChevronRight size={14} /></button></td>
                        </> : <>
                          <td><div className="report-cell"><span className={`report-avatar ${r.color}`}>{r.initials}</span><div><strong>{r.type}</strong><small>{r.id} · {r.date}</small></div></div></td>
                          <td className="location-cell">{r.location}</td>
                          <td><Status>{r.status}</Status></td>
                          <td><span className={`priority priority-${r.priority.toLowerCase()}`}><i />{r.priority}</span></td>
                          <td><button className="more-button" onClick={(e) => { e.stopPropagation(); handleRowOpen(r) }} aria-label="Open record"><ChevronRight size={16} /></button></td>
                        </>}
                      </tr>
                    ))}
                    {slug === 'reports' && reportsLoading && tableRows.length === 0 && Array.from({ length: 5 }, (_, index) => <tr className="report-skeleton-row" key={`skeleton-${index}`} aria-hidden="true"><td colSpan={isAdmin ? 9 : 8}><span /><span /><span /></td></tr>)}
                  </tbody>
                </table>
                {slug === 'reports' && reportsLoading && <div className="empty-state" role="status">Loading reports…</div>}
                {slug === 'reports' && reportsError && <div className="empty-state" role="alert">{reportsError}<br /><button className="button-secondary" onClick={() => setReportsRetry((value) => value + 1)}>Retry</button></div>}
                {['inspections','history','actions','notifications'].includes(slug) && queueLoading && <div className="empty-state" role="status">Loading {heading.toLowerCase()}…</div>}
                {['inspections','history','actions','notifications'].includes(slug) && queueError && <div className="empty-state" role="alert">{queueError}</div>}
                {slug === 'users' && usersLoading && <div className="empty-state" role="status">Loading users…</div>}
                {slug === 'users' && usersError && <div className="empty-state" role="alert">{usersError}<br /><button className="button-secondary" onClick={() => setUsersRetry((value) => value + 1)}>Retry</button></div>}
                {tableRows.length === 0 && !reportsLoading && !reportsError && !queueLoading && !queueError && !(slug === 'users' && (usersLoading || usersError)) && <div className="empty-state">{slug === 'reports' ? 'No reports match these filters.' : `No records found in ${heading.toLowerCase()}.`}</div>}
              </div>
              {slug === 'inspections' && <div className="table-footer" aria-label="Inspection pages"><span>Showing {Math.min(inspectionPage * 25 + 1, inspectionsList.length)}–{inspectionPage * 25 + inspectionsList.length} on page {inspectionPage + 1}</span><div style={{ display: 'flex', gap: 8, alignItems: 'center' }}><button className="pagination-arrow" aria-label="Previous inspection page" disabled={inspectionPage === 0 || queueLoading} onClick={() => setInspectionPage((page) => Math.max(0, page - 1))}><ChevronRight size={15} style={{ transform: 'rotate(180deg)' }} /></button><span>Page {inspectionPage + 1} of {Math.max(1, inspectionTotalPages)}</span><button className="pagination-arrow" aria-label="Next inspection page" disabled={inspectionPage + 1 >= inspectionTotalPages || queueLoading} onClick={() => setInspectionPage((page) => page + 1)}><ChevronRight size={15} /></button></div></div>}
              {slug === 'reports' && reportsTotalElements > 0 && (
                <div className="table-footer" aria-label="Report pages">
                  <span>Showing {reportsPage * 25 + 1}–{Math.min((reportsPage + 1) * 25, reportsTotalElements)} of {reportsTotalElements}</span>
                  <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
                    <button className="pagination-arrow" aria-label="Previous page" disabled={reportsPage === 0 || reportsLoading} onClick={() => setReportsPage((page) => Math.max(0, page - 1))}><ChevronRight size={15} style={{ transform: 'rotate(180deg)' }} /></button>
                    <span>Page {reportsPage + 1} of {Math.max(1, reportsTotalPages)}</span>
                    <button className="pagination-arrow" aria-label="Next page" disabled={reportsPage + 1 >= reportsTotalPages || reportsLoading} onClick={() => setReportsPage((page) => page + 1)}><ChevronRight size={15} /></button>
                  </div>
                </div>
              )}
              {slug === 'users' && usersTotal > 0 && <div className="table-footer" aria-label="User pages">
                <span>Showing {usersPage * 25 + 1}–{Math.min((usersPage + 1) * 25, usersTotal)} of {usersTotal}</span>
                <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
                  <button className="pagination-arrow" aria-label="Previous users page" disabled={usersPage === 0 || usersLoading} onClick={() => setUsersPage((page) => Math.max(0, page - 1))}><ChevronRight size={15} style={{ transform: 'rotate(180deg)' }} /></button>
                  <span>Page {usersPage + 1} of {Math.max(1, Math.ceil(usersTotal / 25))}</span>
                  <button className="pagination-arrow" aria-label="Next users page" disabled={(usersPage + 1) * 25 >= usersTotal || usersLoading} onClick={() => setUsersPage((page) => page + 1)}><ChevronRight size={15} /></button>
                </div>
              </div>}
            </section>
            <section className="surface hotspot-card">
              <div className="card-head"><div><h3>Recent activity</h3><p>Authority workspace updates</p></div><MoreHorizontal size={18} /></div>
              {recentActivityItems.length === 0 && <div className="empty-state">No recent activity is available for this queue.</div>}
              {recentActivityItems.map((x) => (
                <div className="activity-item" key={`${x.title}-${x.sub}`}><i className={`activity-dot ${x.c}`} /><div><strong>{x.title}</strong><span>{x.sub}</span></div><small>{x.time}</small></div>
              ))}
            </section>
          </div>
          <section className="surface map-card wide-map-card"><div className="card-head"><div><h3>Regional activity</h3><p>Illustrative Bhopal map · not a verified environmental survey</p></div><Link to="/app/map" className="text-link">Open map <ArrowRight size={14} /></Link></div><Suspense fallback={<div className="empty-state" role="status">Loading interactive map…</div>}><MiniMap /></Suspense></section>
        </>
      )}

      {saved && <div className="toast-message" role="status"><Check size={16} />{toastMsg || 'Action recorded.'}<button onClick={() => setSaved(false)} aria-label="Close">×</button></div>}
    </div>
  )
}
