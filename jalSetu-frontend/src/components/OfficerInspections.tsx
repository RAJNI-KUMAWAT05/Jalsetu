import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, CheckCircle2, Circle, MapPin } from 'lucide-react'
import { api, API_BASE_URL, actionApi, apiErrorMessage, dashboardApi, getStoredUser, inspectionApi, reportApi, reportResolutionApi } from '../api'
import './inspection-final.css'

type Row = Record<string, any>
const fmt = (value?: string | null) => value ? new Date(value).toLocaleString('en-IN') : '—'
const statusName = (s?: string) => (s || 'UNKNOWN').replaceAll('_', ' ').toLowerCase().replace(/^\w/, c => c.toUpperCase())
const pageContent = (r: any) => r?.data?.data?.content ?? []

function useInspection(id?: string) {
  const [inspection, setInspection] = useState<Row | null>(null)
  const [report, setReport] = useState<Row | null>(null)
  const [reportError, setReportError] = useState('')
  const [reportLoading, setReportLoading] = useState(false)
  const [loading, setLoading] = useState(true)
  const [actions, setActions] = useState<Row[]>([])
  const [evidence, setEvidence] = useState<Row[]>([])
  const [error, setError] = useState('')
  const requestSequence = useRef(0)
  const load = useCallback(async () => {
    const sequence = ++requestSequence.current
    if (!id || !Number.isSafeInteger(Number(id)) || Number(id) <= 0) {
      setInspection(null); setReport(null); setError('This inspection URL does not contain a valid numeric inspection ID.')
      setLoading(false); setReportLoading(false); return
    }
    setLoading(true)
    setError('')
    setReportLoading(true)
    setReportError('')
    try {
      const response = await inspectionApi.getById(Number(id))
      const item = response.data?.data
      if (sequence !== requestSequence.current) return
      if (!item?.id) throw new Error('The inspection service returned no inspection record.')
      setInspection(item)
      if (item?.reportId != null) {
        try {
          const reportResponse = await reportApi.getById(Number(item.reportId))
          const linked = reportResponse.data?.data
          if (Number(linked?.id) !== Number(item.reportId)) throw new Error('The linked report ID did not match the inspection response.')
          if (sequence === requestSequence.current) setReport(linked)
        } catch (e) {
          if (sequence !== requestSequence.current) return
          const status = (e as { response?: { status?: number } })?.response?.status
          setReport(null)
          setReportError(status === 403
            ? `You can access inspection ${item.inspectionCode || `#${item.id}`}, but the linked report #${item.reportId} denied access. Ask an administrator to verify that the report and latest inspection assignments match.`
            : status === 404
              ? `The linked pollution report #${item.reportId} was not found.`
              : apiErrorMessage(e, `Report #${item.reportId} could not be loaded. Retry to check the linked report details.`))
        } finally { if (sequence === requestSequence.current) setReportLoading(false) }
      } else {
        setReport(null); setReportError(''); setReportLoading(false)
      }
      const [actionsResult, evidenceResult] = await Promise.allSettled([
        actionApi.list({ page: 0, size: 100 }), inspectionApi.getEvidence(Number(id)),
      ])
      if (sequence !== requestSequence.current) return
      if (actionsResult.status === 'fulfilled') {
        setActions(pageContent(actionsResult.value).filter((a: Row) => Number(a.inspectionId) === Number(id)))
      }
      if (evidenceResult.status === 'fulfilled') setEvidence(evidenceResult.value.data?.data ?? [])
    } catch (e) {
      if (sequence === requestSequence.current) setError(apiErrorMessage(e, 'Could not load this inspection.'))
    } finally { if (sequence === requestSequence.current) setLoading(false) }
  }, [id])
  useEffect(() => {
    setInspection(null); setReport(null); setActions([]); setEvidence([]); setError(''); setReportError('')
    void load()
    return () => { requestSequence.current++ }
  }, [load])
  return { inspection, report, actions, evidence, loading, reportLoading, error, reportError, reload: load }
}

function EvidenceGallery({ items }: { items: Row[] }) {
  const [urls, setUrls] = useState<Record<number, string>>({})
  useEffect(() => {
    let disposed = false
    const created: string[] = []
    Promise.all(items.map(async item => {
      try {
        const response = await api.get(`${API_BASE_URL}${item.url}`, { responseType: 'blob' })
        const url = URL.createObjectURL(response.data)
        created.push(url)
        if (!disposed) setUrls(current => ({ ...current, [item.id]: url }))
      } catch { /* Show an unavailable tile instead of a broken image icon. */ }
    }))
    return () => { disposed = true; created.forEach(url => URL.revokeObjectURL(url)) }
  }, [items])
  if (!items.length) return <p className="of-muted">No evidence uploaded yet.</p>
  return <div className="of-evidence-grid">{items.map(item => <a key={item.id} href={urls[item.id] || undefined} target="_blank" rel="noreferrer" className="of-evidence-tile">
    {urls[item.id] ? <img src={urls[item.id]} alt={item.originalFileName || 'Inspection evidence'} /> : <span className="of-image-unavailable">Image unavailable</span>}
    <strong>{item.originalFileName || item.fileName}</strong><small>{fmt(item.createdAt)}</small>
  </a>)}</div>
}

function SelectedFilePreviews({ files }: { files: File[] }) {
  const [urls, setUrls] = useState<string[]>([])
  useEffect(() => {
    const next = files.map(file => URL.createObjectURL(file))
    setUrls(next)
    return () => next.forEach(url => URL.revokeObjectURL(url))
  }, [files])
  return urls.length ? <div className="of-evidence-grid">{urls.map((url, index) => <div className="of-evidence-tile" key={`${files[index]?.name}-${index}`}><img src={url} alt={files[index]?.name || 'Selected evidence preview'}/><strong>{files[index]?.name}</strong></div>)}</div> : null
}

function ActionEvidence({ actionId }: { actionId: number }) {
  const [items, setItems] = useState<Row[]>([])
  useEffect(() => { let active = true; actionApi.getEvidence(actionId).then(r => { if (active) setItems(r.data?.data ?? []) }).catch(() => {}); return () => { active = false } }, [actionId])
  return <EvidenceGallery items={items}/>
}

export function OfficerInspectionsPage() {
  const [rows, setRows] = useState<Row[]>([])
  const [stats, setStats] = useState<Row | null>(null)
  const [error, setError] = useState('')
  const [filter, setFilter] = useState('ALL')
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(1)
  const [resolutionCount, setResolutionCount] = useState(0)
  useEffect(() => {
    let active = true
    Promise.all([inspectionApi.list({ page, size: 20 }), dashboardApi.officer(), reportApi.list({ status: 'ACTION_IN_PROGRESS', page: 0, size: 100 })]).then(([inspectionResponse, dashboardResponse, reportResponse]) => {
      if (!active) return
      setRows(pageContent(inspectionResponse)); setTotalPages(Math.max(1, inspectionResponse.data?.data?.totalPages ?? 1)); setStats(dashboardResponse.data?.data ?? null)
      setResolutionCount(pageContent(reportResponse).filter((report: Row) => report.resolutionReviewStatus === 'REQUESTED').length)
    }).catch(e => { if (active) setError(apiErrorMessage(e, 'Could not load assigned inspections.')) })
    return () => { active = false }
  }, [page])
  const visible = useMemo(() => rows.filter(r => filter === 'ALL' || (filter === 'PENDING' ? r.status === 'ASSIGNED' : filter === 'IN_PROGRESS' ? ['IN_PROGRESS','INFO_REQUESTED'].includes(r.status) : filter === 'AWAITING_REVIEW' ? ['READY_FOR_REVIEW','COMPLETED'].includes(r.status) : r.status === 'APPROVED' || r.status === 'CLOSED')), [rows, filter])
  const inspectionCounts = stats?.inspectionsByStatus || {}
  const actionCounts = stats?.actionsByStatus || {}
  const counts = [
    ['Assigned Inspections', Object.values(inspectionCounts).reduce((sum: number, n: any) => sum + Number(n || 0), 0)],
    ['Pending Inspections', inspectionCounts.ASSIGNED || 0],
    ['In Progress', Number(inspectionCounts.IN_PROGRESS || 0) + Number(inspectionCounts.INFO_REQUESTED || 0)],
    ['Awaiting Review', Number(inspectionCounts.READY_FOR_REVIEW || 0) + Number(inspectionCounts.COMPLETED || 0)],
    ['Corrective Actions', Object.values(actionCounts).reduce((sum: number, n: any) => sum + Number(n || 0), 0)],
    ['Resolution Requests', resolutionCount],
  ]
  return <div className="page-content of-page">
    <header className="of-page-heading"><span>FIELD OPERATIONS</span><h1>My Assigned Inspections</h1><p>Manage field findings, evidence and issue follow-up for inspections assigned to you.</p></header>
    <div className="of-kpis">{counts.map(([label, value]) => <div key={String(label)} className="of-kpi"><span>{label}</span><strong>{value}</strong></div>)}</div>
    <section className="surface of-list-card"><div className="of-list-head"><div><h2>Inspection queue</h2><p>Live assignments from the inspection service</p></div><label>Show <select value={filter} onChange={e => setFilter(e.target.value)}><option value="ALL">All assigned</option><option value="PENDING">Pending</option><option value="IN_PROGRESS">In progress</option><option value="AWAITING_REVIEW">Awaiting review</option><option value="APPROVED">Approved / closed</option></select></label></div>
      {error && <div className="of-error" role="alert">{error}</div>}
      <div className="table-scroll"><table><thead><tr><th>INSPECTION</th><th>LAKE / LOCATION</th><th>CATEGORY</th><th>PRIORITY</th><th>DEADLINE</th><th>STATUS</th><th>ACTION</th></tr></thead><tbody>{visible.map(i => <tr key={i.id}><td><strong>{i.inspectionCode || `#${i.id}`}</strong><small>Report {i.reportCode ? `${i.reportCode} · #${i.reportId}` : 'not linked'}</small></td><td>{i.reportLocationText || i.waterBodyName || 'Location not provided'}</td><td>{statusName(i.reportCategory)}</td><td>{statusName(i.priority)}</td><td>{fmt(i.deadline)}</td><td><span className="of-badge">{statusName(i.status)}</span><small>Report: {statusName(i.reportStatus)}</small></td><td><Link className="button-primary of-open" to={`/app/inspections/${i.id}`}>Open Inspection</Link></td></tr>)}</tbody></table></div>
      <div className="of-pagination"><button className="button-secondary" disabled={page === 0} onClick={() => setPage(value => Math.max(0, value - 1))}>Previous</button><span>Page {page + 1} of {totalPages}</span><button className="button-secondary" disabled={page + 1 >= totalPages} onClick={() => setPage(value => value + 1)}>Next</button></div>
      {!error && !visible.length && <div className="of-empty">No inspections match this view.</div>}
    </section>
  </div>
}

export function OfficerInspectionDetailPage() {
  const { inspectionId } = useParams()
  const navigate = useNavigate()
  const { inspection: i, report, actions, evidence, loading, reportLoading, error, reportError, reload } = useInspection(inspectionId)
  const [findings, setFindings] = useState('')
  const [observations, setObservations] = useState('')
  const [severity, setSeverity] = useState('')
  const [inspectionAt, setInspectionAt] = useState('')
  const [latitude, setLatitude] = useState('')
  const [longitude, setLongitude] = useState('')
  const [requiresAction, setRequiresAction] = useState('')
  const [justification, setJustification] = useState('')
  const [recommended, setRecommended] = useState('')
  const [files, setFiles] = useState<File[]>([])
  const [summary, setSummary] = useState('')
  const [workPerformed, setWorkPerformed] = useState('')
  const [resolutionFiles, setResolutionFiles] = useState<File[]>([])
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const [failure, setFailure] = useState('')
  const [actionNotes, setActionNotes] = useState<Record<number, string>>({})
  const [actionFiles, setActionFiles] = useState<Record<number, File[]>>({})
  const currentUserId = getStoredUser()?.id
  const isAssigned = Boolean(i && Number(i.assignedOfficerId) === Number(currentUserId))
  const resolutionEvidence = useMemo(() => (report?.images ?? []).filter((image: Row) => image.evidenceType === 'RESOLUTION'), [report?.images])
  const findingsSubmitted = ['READY_FOR_REVIEW','COMPLETED','APPROVED','CLOSED'].includes(i?.status)
  const actionRequired = i?.correctiveActionRequired === true
  useEffect(() => { if (!i) return; setFindings(i.findings || ''); setObservations(i.additionalObservations || ''); setSeverity(i.observedSeverity || ''); setRequiresAction(i.correctiveActionRequired == null ? '' : String(i.correctiveActionRequired)); setJustification(i.resolutionJustification || ''); setRecommended(i.recommendedAction || ''); setInspectionAt(i.inspectionAt ? new Date(i.inspectionAt).toISOString().slice(0,16) : ''); setLatitude(String(i.latitude ?? i.reportLatitude ?? '')); setLongitude(String(i.longitude ?? i.reportLongitude ?? '')) }, [i?.id])
  useEffect(() => { if (report) { setSummary(report.resolutionSummary || ''); setWorkPerformed(report.resolutionSummary || justification || recommended || '') } }, [report?.id])
  const changeInspection = async (payload: Row, success: string) => {
    setBusy(true); setFailure(''); setMessage('')
    try { await inspectionApi.update(Number(i?.id), payload); setMessage(success); await reload() }
    catch (e) { setFailure(apiErrorMessage(e, 'Could not save inspection changes.')) }
    finally { setBusy(false) }
  }
  const start = () => changeInspection({ status: 'IN_PROGRESS' }, 'Inspection started and saved.')
  const saveFindings = async (submit: boolean) => {
    if (!findings.trim() || !severity || requiresAction === '' || (requiresAction === 'false' && !justification.trim()) || (requiresAction === 'true' && !recommended.trim())) { setFailure('Complete findings, observed severity and the corrective-action decision before saving.'); return }
    setBusy(true); setFailure(''); setMessage('')
    try {
      await inspectionApi.update(Number(i?.id), { findings, additionalObservations: observations, observedSeverity: severity, correctiveActionRequired: requiresAction === 'true', resolutionJustification: requiresAction === 'false' ? justification : undefined, recommendedAction: requiresAction === 'true' ? recommended : undefined, inspectionAt: inspectionAt ? new Date(inspectionAt).toISOString() : undefined, latitude: latitude !== '' ? Number(latitude) : undefined, longitude: longitude !== '' ? Number(longitude) : undefined })
      if (files.length) { const form = new FormData(); files.forEach(f => form.append('images', f)); await inspectionApi.uploadEvidence(Number(i?.id), form); setFiles([]); await reload() }
      if (submit) await inspectionApi.update(Number(i?.id), { status: 'READY_FOR_REVIEW' })
      setMessage(submit ? 'Inspection submitted for Admin review.' : 'Inspection findings saved.')
      await reload()
    } catch (e) { setFailure(apiErrorMessage(e, 'Findings could not be saved. Your text remains in the form; retry when ready.')) }
    finally { setBusy(false) }
  }
  const uploadActionEvidence = async (actionId: number) => {
    const chosen = actionFiles[actionId] || []; if (!chosen.length) { setFailure('Choose at least one completion photo.'); return }
    setBusy(true); setFailure('')
    try { const form = new FormData(); chosen.forEach(f => form.append('images', f)); await actionApi.uploadEvidence(actionId, form); setActionFiles(v => ({ ...v, [actionId]: [] })); setMessage('Corrective-action evidence uploaded.'); await reload() }
    catch (e) { setFailure(apiErrorMessage(e, 'Evidence upload failed.')) } finally { setBusy(false) }
  }
  const updateAction = async (action: Row, status: string) => {
    if (status === 'COMPLETED' && !window.confirm('Confirm the corrective work was completed at the reported site?')) return
    setBusy(true); setFailure('')
    try { await actionApi.update(action.id, { status, completionNotes: actionNotes[action.id] || action.completionNotes || undefined, workLocationConfirmed: status === 'COMPLETED' ? true : undefined }); setMessage(status === 'COMPLETED' ? 'Corrective action submitted for Admin review.' : 'Corrective action started.'); await reload() }
    catch (e) { setFailure(apiErrorMessage(e, 'Corrective action could not be updated.')) } finally { setBusy(false) }
  }
  const requestResolution = async () => {
    if (!report?.id || !summary.trim() || !workPerformed.trim() || (!resolutionFiles.length && !resolutionEvidence.length)) { setFailure('Enter a resolution summary, work performed and attach at least one completion photo.'); return }
    setBusy(true); setFailure(''); setMessage('')
    try {
      if (resolutionFiles.length) {
        const body = new FormData(); resolutionFiles.forEach(file => body.append('images', file))
        await reportResolutionApi.uploadEvidence(Number(report.id), body)
        setResolutionFiles([])
        await reload()
      }
      await reportResolutionApi.request(Number(report.id), `${summary.trim()}\n\nWork performed: ${workPerformed.trim()}`)
      setResolutionFiles([]); setMessage('Resolution request submitted to Admin for review.'); await reload()
    } catch (e) { setFailure(apiErrorMessage(e, 'Resolution request failed. Your summary and selected files are preserved; retry after addressing the error.')) }
    finally { setBusy(false) }
  }
  if (error) return <div className="page-content"><div className="of-error" role="alert">{error}<button type="button" onClick={() => void reload()}>Retry</button></div><Link to="/app/inspections">Back to My Assigned Inspections</Link></div>
  if (!i) return <div className="page-content of-loading" role="status">{loading ? 'Loading inspection…' : 'Inspection details are unavailable.'}</div>
  if (!isAssigned) return <div className="page-content"><div className="of-error" role="alert">This inspection is not assigned to your account.</div><Link to="/app/inspections">Back to My Assigned Inspections</Link></div>
  const noLinkedReport = i.reportId == null
  const stages = [
    ['Inspection Assigned', Boolean(i.assignmentDate || i.createdAt), i.assignmentDate || i.createdAt], ['Inspection Started', Boolean(i.startedAt), i.startedAt],
    ['Findings Submitted', findingsSubmitted, i.findingsSubmittedAt], ['Inspection Approved', ['APPROVED','CLOSED'].includes(i.status), i.approvedAt],
    ...(actionRequired ? [['Corrective Action', actions.length > 0 && actions.every(a => a.status === 'APPROVED'), actions.length && actions.every(a => a.status === 'APPROVED') ? actions[actions.length - 1].approvedAt : undefined]] : []),
      ['Resolution Requested', report?.resolutionReviewStatus === 'REQUESTED' || report?.resolutionReviewStatus === 'APPROVED' || report?.status === 'RESOLVED', report?.resolutionRequestedAt],
    ['Resolution Approved', report?.resolutionReviewStatus === 'APPROVED', report?.resolvedAt], ['Issue Resolved', report?.status === 'RESOLVED', report?.resolvedAt],
  ] as [string, boolean, string | undefined][]
  const canRequestResolution = !noLinkedReport && report?.status === 'ACTION_IN_PROGRESS' && ['APPROVED','CLOSED'].includes(i.status) && (!actionRequired || (actions.length > 0 && actions.every(a => a.status === 'APPROVED'))) && !['REQUESTED','APPROVED'].includes(report?.resolutionReviewStatus || '')
  return <div className="page-content of-page of-detail">
    <button className="of-back" onClick={() => navigate('/app/inspections')}><ArrowLeft size={16}/> Back to My Inspections</button>
    <header className="of-detail-heading"><div><span>FIELD INSPECTION</span><h1>{i.inspectionCode || `Inspection #${i.id}`}</h1><p><MapPin size={15}/>{report?.locationText || i.reportLocationText || i.waterBodyName || 'Location not provided'}</p></div><span className="of-badge large">{statusName(i.status)}</span></header>
    {(message || failure) && <div className={failure ? 'of-error' : 'of-success'} role="status">{failure || message}</div>}
    {noLinkedReport ? <div className="of-warning" role="alert">This inspection has no linked Pollution Report ID. Issue resolution is unavailable until an administrator links the correct report.</div> : reportError ? <div className="of-warning" role="alert">{reportError}<button type="button" onClick={() => void reload()}>Retry report</button></div> : null}
    {i.status !== 'ASSIGNED' && !i.startedAt && <div className="of-warning" role="status">This historical inspection is {statusName(i.status)}, but no start event was recorded. No start time has been inferred.</div>}
    {findingsSubmitted && !i.findingsSubmittedAt && <div className="of-warning" role="status">This historical inspection status indicates findings were submitted, but no findings submission timestamp was recorded.</div>}
    {findingsSubmitted && !i.findings && <div className="of-warning" role="status">The inspection status indicates findings were submitted, but no findings are present in the inspection response. Verify the persisted record before proceeding.</div>}
    {['APPROVED','CLOSED'].includes(i.status) && !i.approvedAt && <div className="of-warning" role="status">This historical inspection status is {statusName(i.status)}, but no approval timestamp was recorded.</div>}
    {report?.status === 'RESOLVED' && report.resolutionReviewStatus !== 'APPROVED' && <div className="of-error" role="alert">Data consistency issue: this report is RESOLVED without an approved resolution review. Contact an administrator.</div>}
    <section className="of-progress surface"><h2>Workflow progress</h2><div className="of-stages">{stages.map(([label, done, at]) => <div key={label} className={`of-stage ${done ? 'done' : ''}`}>{done ? <CheckCircle2 size={18}/> : <Circle size={18}/>}<span>{label}<small>{at ? fmt(at) : done ? 'Recorded; time unavailable' : 'Not recorded'}</small></span></div>)}</div></section>
    <section className="of-report surface"><h2>Pollution report summary</h2>{report ? <div className="of-report-grid"><div><small>Report</small><strong>{report.reportCode} · #{report.id}</strong></div><div><small>Category / severity</small><strong>{statusName(report.category)} · {statusName(report.severity)}</strong></div><div><small>Report status</small><strong>{statusName(report.status)}</strong></div><div className="wide"><small>Description</small><p>{report.description}</p></div><div className="wide"><small>Reported location</small><p>{report.locationText}</p></div></div> : <div className="of-muted">{noLinkedReport ? 'No linked report is recorded.' : reportLoading ? 'Loading authoritative report details…' : reportError || `Report #${i.reportId} could not be loaded.`}{!noLinkedReport && !reportLoading && <button type="button" onClick={() => void reload()}>Retry</button>}</div>}</section>
    <div className="of-columns"><section className="surface of-card"><h2>Findings & evidence</h2><div className="of-current"><span>Inspection started</span><strong>{fmt(i.startedAt)}</strong><span>Inspection submitted</span><strong>{fmt(i.completedAt)}</strong><span>Admin review</span><strong>{statusName(i.status)}{i.reviewNotes ? ` · ${i.reviewNotes}` : ''}</strong></div>
      {i.status === 'ASSIGNED' && <button className="button-primary" disabled={busy} onClick={() => void start()}>Start Inspection</button>}
      {['IN_PROGRESS','INFO_REQUESTED'].includes(i.status) && <><label>Inspection observations<textarea value={findings} onChange={e => setFindings(e.target.value)} rows={5} placeholder="Describe what you observed at the reported location"/></label><label>Additional notes<textarea value={observations} onChange={e => setObservations(e.target.value)} rows={3}/></label><label>Observed severity<select value={severity} onChange={e => setSeverity(e.target.value)}><option value="">Select severity</option>{['LOW','MEDIUM','HIGH','CRITICAL'].map(s => <option key={s} value={s}>{statusName(s)}</option>)}</select></label><label>Inspection date and time<input type="datetime-local" value={inspectionAt} onChange={e => setInspectionAt(e.target.value)}/></label><div className="of-coordinates"><label>Confirmed latitude<input type="number" step="any" value={latitude} onChange={e => setLatitude(e.target.value)}/></label><label>Confirmed longitude<input type="number" step="any" value={longitude} onChange={e => setLongitude(e.target.value)}/></label></div><label>Corrective action required?<select value={requiresAction} onChange={e => setRequiresAction(e.target.value)}><option value="">Select one</option><option value="true">Yes</option><option value="false">No</option></select></label>{requiresAction === 'true' && <label>Recommended work<textarea value={recommended} onChange={e => setRecommended(e.target.value)} rows={3}/></label>}{requiresAction === 'false' && <label>Why no corrective action is needed<textarea value={justification} onChange={e => setJustification(e.target.value)} rows={3}/></label>}<label className="of-file">Inspection photographs<input type="file" accept="image/jpeg,image/png,image/webp" multiple onChange={e => setFiles(Array.from(e.target.files || []))}/><small>{files.map(f => f.name).join(', ') || 'Select up to five images, 5 MB each.'}</small></label><SelectedFilePreviews files={files}/><div className="of-actions"><button className="button-secondary" disabled={busy} onClick={() => void saveFindings(false)}>Save Inspection Findings</button><button className="button-primary" disabled={busy || !findings.trim() || !severity || !files.length && !evidence.length} onClick={() => void saveFindings(true)}>{busy ? 'Submitting…' : 'Submit Inspection for Review'}</button></div></>}
      {findingsSubmitted && <><p className="of-muted">Findings submitted for Admin review. {i.reviewNotes || ''}</p><EvidenceGallery items={evidence}/></>}
    </section>
    <section className="surface of-card"><h2>Corrective actions</h2>{!actionRequired && i.correctiveActionRequired === false && <p className="of-muted">No corrective action required: {i.resolutionJustification || 'Justification recorded in findings.'}</p>}{actionRequired && !actions.length && <div className="of-warning">Corrective action is required. Await Admin assignment before resolution can be requested.</div>}{actions.map(action => <article key={action.id} className="of-action"><div className="of-action-head"><strong>{action.actionCode} · {action.title}</strong><span className="of-badge">{statusName(action.status)}</span></div><p>{action.description}</p>{action.dueDate && <small>Due {fmt(action.dueDate)}</small>}{action.reviewNotes && <div className="of-warning">Admin review: {action.reviewNotes}</div>}<ActionEvidence actionId={action.id}/>{['PENDING','INFO_REQUESTED','REJECTED'].includes(action.status) && <button className="button-primary" disabled={busy} onClick={() => void updateAction(action, 'IN_PROGRESS')}>Start Corrective Action</button>}{action.status === 'IN_PROGRESS' && <><label>Work performed<textarea rows={3} value={actionNotes[action.id] ?? action.completionNotes ?? ''} onChange={e => setActionNotes(v => ({ ...v, [action.id]: e.target.value }))}/></label><label className="of-file">Completion photos<input type="file" accept="image/jpeg,image/png,image/webp" multiple onChange={e => setActionFiles(v => ({ ...v, [action.id]: Array.from(e.target.files || []) }))}/><small>{(actionFiles[action.id] || []).map(f => f.name).join(', ') || 'Choose completion evidence.'}</small></label><button className="button-secondary" disabled={busy} onClick={() => void uploadActionEvidence(action.id)}>Upload Evidence</button><button className="button-primary" disabled={busy || !(actionNotes[action.id] || action.completionNotes || '').trim()} onClick={() => void updateAction(action, 'COMPLETED')}>Submit Completion for Admin Review</button></>}</article>)}</section></div>
    <section className="surface of-resolution"><h2>Issue resolution</h2>{report?.resolutionReviewStatus === 'REQUESTED' && <div className="of-warning">Awaiting Admin Review. The issue remains {statusName(report.status)}.</div>}{report?.resolutionReviewStatus === 'REJECTED' && <div className="of-warning">Changes Requested: {report.resolutionReviewNotes || 'Review the comments and resubmit.'}</div>}{report?.status === 'RESOLVED' && <div className="of-success">Resolution Approved · Issue resolved {fmt(report.resolvedAt)}.</div>}
      {canRequestResolution ? <><label>Resolution summary<textarea rows={4} value={summary} onChange={e => setSummary(e.target.value)} placeholder="Summarize the final condition at the reported location."/></label><label>Work performed / reason no action was required<textarea rows={4} value={workPerformed} onChange={e => setWorkPerformed(e.target.value)} placeholder="Describe the work completed and confirm the final site condition."/></label><label className="of-file">Completion evidence<input type="file" accept="image/jpeg,image/png,image/webp" multiple onChange={e => setResolutionFiles(Array.from(e.target.files || []))}/><small>{resolutionFiles.map(f => f.name).join(', ') || (resolutionEvidence.length ? 'Evidence uploaded and saved.' : 'Attach at least one final condition photo.')}</small></label><SelectedFilePreviews files={resolutionFiles}/><button type="button" className="button-primary" disabled={busy || !summary.trim() || !workPerformed.trim() || (!resolutionFiles.length && !resolutionEvidence.length)} onClick={() => void requestResolution()}>{busy ? 'Submitting…' : report?.resolutionReviewStatus === 'REJECTED' ? 'Resubmit Resolution Request' : 'Request Issue Resolution'}</button></> : !report?.status && !noLinkedReport ? <p className="of-muted">Loading report status…</p> : report?.status !== 'RESOLVED' && report?.resolutionReviewStatus !== 'REQUESTED' && <div className="of-muted">Resolution opens after Admin approves this inspection{actionRequired ? ' and every required corrective action' : ''}. {actionRequired && !actions.every(a => a.status === 'APPROVED') ? 'Corrective action approval is still pending.' : ''}</div>}
      {resolutionEvidence.length > 0 && <EvidenceGallery items={resolutionEvidence}/>}
    </section>
  </div>
}

export function AdminResolutionReviewPage() {
  const [rows, setRows] = useState<Row[]>([])
  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(1)
  const [selected, setSelected] = useState<Row | null>(null)
  const [inspection, setInspection] = useState<Row | null>(null)
  const [actions, setActions] = useState<Row[]>([])
  const [inspectionEvidence, setInspectionEvidence] = useState<Row[]>([])
  const [history, setHistory] = useState<Row[]>([])
  const [notes, setNotes] = useState('')
  const [error, setError] = useState('')
  const [detailsError, setDetailsError] = useState('')
  const [loading, setLoading] = useState(true)
  const [detailsLoading, setDetailsLoading] = useState(false)
  const [busy, setBusy] = useState(false)
  const loadSequence = useRef(0)
  const load = useCallback(async (requestedPage = page) => {
    const sequence = ++loadSequence.current
    setLoading(true); setError('')
    try {
      const response = await reportApi.list({ status: 'ACTION_IN_PROGRESS', page: requestedPage, size: 25 })
      if (sequence !== loadSequence.current) return
      const result = response.data?.data
      setRows((result?.content ?? []).filter((report: Row) => report.resolutionReviewStatus === 'REQUESTED'))
      setPage(result?.page ?? requestedPage); setTotalPages(Math.max(1, result?.totalPages ?? 1))
    } catch (e) { if (sequence === loadSequence.current) setError(apiErrorMessage(e, 'Could not load pending resolutions.')) }
    finally { if (sequence === loadSequence.current) setLoading(false) }
  }, [page])
  useEffect(() => { void load(0); return () => { loadSequence.current++ } }, [])
  const openReview = async (reportId: number) => {
    setDetailsLoading(true); setDetailsError(''); setSelected(null); setInspection(null); setActions([]); setInspectionEvidence([]); setHistory([]); setNotes('')
    try {
      const [reportResponse, inspectionResponse, actionResponse, historyResponse] = await Promise.all([
        reportApi.getById(reportId), inspectionApi.list({ reportId, page: 0, size: 20 }),
        actionApi.list({ reportId, page: 0, size: 50 }), reportApi.getHistory(reportId),
      ])
      const report = reportResponse.data?.data; const inspectionRows = pageContent(inspectionResponse)
      const latestInspection = inspectionRows[0] ?? null
      setSelected(report); setInspection(latestInspection); setActions(pageContent(actionResponse)); setHistory(historyResponse.data?.data ?? [])
      if (latestInspection) setInspectionEvidence((await inspectionApi.getEvidence(Number(latestInspection.id))).data?.data ?? [])
    } catch (e) { setDetailsError(apiErrorMessage(e, 'Could not load the resolution review details.')) }
    finally { setDetailsLoading(false) }
  }
  const review = async (approve: boolean) => {
    if (!selected || busy) return
    if (!approve && notes.trim().length < 5) { setDetailsError('Add at least five characters explaining what needs to change.'); return }
    if (approve && !window.confirm(`Approve resolution for ${selected.reportCode} and mark this issue resolved?`)) return
    setBusy(true); setDetailsError('')
    try {
      if (approve) await reportResolutionApi.approve(Number(selected.id), String(selected.resolutionSummary || ''))
      else await reportResolutionApi.reject(Number(selected.id), notes.trim())
      setSelected(null); await load(page)
    } catch (e) { setDetailsError(apiErrorMessage(e, approve ? 'Resolution approval failed.' : 'Resolution could not be returned.')) }
    finally { setBusy(false) }
  }
  return <div className="page-content of-page"><header className="of-page-heading"><span>AUTHORITY REVIEW</span><h1>Resolution Requests</h1><p>Review inspection findings and final field evidence before resolving an issue.</p></header>
    {error && <div className="of-error" role="alert">{error}<button type="button" onClick={() => void load(page)}>Retry</button></div>}
    {loading ? <div className="surface of-empty" role="status">Loading pending resolution requests…</div> : !rows.length ? <div className="surface of-empty">No resolution requests are awaiting review on this page.</div> : <section className="surface of-list-card"><div className="table-scroll"><table><thead><tr><th>REPORT</th><th>LOCATION</th><th>CATEGORY / SEVERITY</th><th>OFFICER</th><th>REQUESTED</th><th>ACTION</th></tr></thead><tbody>{rows.map(report => <tr key={report.id}><td><strong>{report.reportCode}</strong><small>#{report.id}</small></td><td>{report.locationText}</td><td>{statusName(report.category)} · {statusName(report.severity)}</td><td>{report.assignedOfficerName || '—'}</td><td>{fmt(report.resolutionRequestedAt)}</td><td><button className="button-primary of-open" type="button" onClick={() => void openReview(Number(report.id))}>Review request</button></td></tr>)}</tbody></table></div><div className="of-pagination"><button className="button-secondary" disabled={page <= 0 || loading} onClick={() => void load(page - 1)}>Previous</button><span>Page {page + 1} of {totalPages}</span><button className="button-secondary" disabled={page + 1 >= totalPages || loading} onClick={() => void load(page + 1)}>Next</button></div></section>}
    {detailsLoading && <div className="surface of-empty" role="status">Loading review evidence…</div>}
    {detailsError && <div className="of-error" role="alert">{detailsError}{selected && <button type="button" onClick={() => void openReview(Number(selected.id))}>Retry details</button>}</div>}
    {selected && !detailsLoading && <section className="surface of-review-card"><button type="button" className="of-back" onClick={() => setSelected(null)}><ArrowLeft size={16}/> Back to requests</button><div className="of-action-head"><h2>{selected.reportCode} · #{selected.id}</h2><span className="of-badge">Awaiting Admin Review</span></div><p>{selected.locationText} · {statusName(selected.category)} · {statusName(selected.severity)} · {statusName(selected.status)}</p><p><strong>Citizen:</strong> {selected.reporterName || 'Unavailable'} · <strong>Requesting officer:</strong> {selected.resolutionRequestedByName || selected.assignedOfficerName || '—'} · <strong>Requested:</strong> {fmt(selected.resolutionRequestedAt)}</p><h3>Original pollution report</h3><p>{selected.description}</p><p><strong>Coordinates:</strong> {selected.latitude ?? '—'}, {selected.longitude ?? '—'}</p><h3>Inspection {inspection?.inspectionCode || 'not found'}</h3>{inspection ? <><p><strong>Status:</strong> {statusName(inspection.status)} · <strong>Inspection time:</strong> {fmt(inspection.inspectionAt)} · <strong>Approved:</strong> {fmt(inspection.approvedAt)}</p><p><strong>Findings:</strong> {inspection.findings || 'No findings recorded.'}</p><p><strong>Observed severity:</strong> {statusName(inspection.observedSeverity)} · <strong>Recommendation / reason:</strong> {inspection.recommendedAction || inspection.resolutionJustification || '—'}</p><EvidenceGallery items={inspectionEvidence}/></> : <p>No linked inspection was returned.</p>}<h3>Corrective actions</h3>{actions.length ? actions.map(action => <article key={action.id} className="of-action"><div className="of-action-head"><strong>{action.actionCode} · {action.title}</strong><span className="of-badge">{statusName(action.status)}</span></div><p>{action.description}</p><p>{action.completionNotes || 'No completion notes.'}{action.reviewNotes ? ` · Review: ${action.reviewNotes}` : ''}</p><ActionEvidence actionId={Number(action.id)}/></article>) : <p>No corrective actions are linked to this report.</p>}<h3>Resolution summary</h3><p>{selected.resolutionSummary}</p><EvidenceGallery items={(selected.images || []).filter((image: Row) => image.evidenceType === 'RESOLUTION')}/><h3>Status and review history</h3>{history.length ? <div className="of-report-list">{history.map(item => <p key={item.id}>{item.fromStatus ? `${statusName(item.fromStatus)} → ` : ''}{statusName(item.toStatus)} · {fmt(item.createdAt)} · {item.remarks || 'Status updated'}</p>)}</div> : <p>No status history is available.</p>}<label>Return comments<textarea rows={3} value={notes} onChange={e => setNotes(e.target.value)} placeholder="Explain what evidence or work needs to change."/></label><div className="of-actions"><button className="button-secondary" disabled={busy || notes.trim().length < 5} onClick={() => void review(false)}>Return for Changes</button><button className="button-primary" disabled={busy || !selected.resolutionSummary} onClick={() => void review(true)}>{busy ? 'Saving…' : 'Approve Resolution'}</button></div></section>}
  </div>
}
