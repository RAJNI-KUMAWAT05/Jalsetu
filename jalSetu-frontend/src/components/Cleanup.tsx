import { lazy, Suspense, useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowLeft, ArrowRight, BadgeCheck, CheckCircle2, Coins, ExternalLink, HandHeart, ImagePlus, Leaf, LoaderCircle, MapPin, Recycle, ShieldCheck, X } from 'lucide-react'
import { api, apiErrorMessage, cleanupApi, getStoredUser, userApi } from '../api'
import { useBackendRefresh } from '../api/useBackendRefresh'
import { MediaCapture } from './MediaCapture'

const LocationPicker = lazy(() => import('./MapViews').then((module) => ({ default: module.LocationPicker })))

const cleanupCategories = [
  { value: 'PLASTIC_WASTE', label: 'Plastic waste' },
  { value: 'MIXED_GARBAGE', label: 'Mixed garbage' },
  { value: 'ORGANIC_DEBRIS', label: 'Organic debris' },
  { value: 'FLOATING_WASTE', label: 'Floating waste' },
  { value: 'OTHER', label: 'Other cleanup' },
]

type Evidence = { id: number; stage: string; fileName: string; contentType: string; url: string }
type Contribution = {
  id: number; citizenId: number; citizenName: string; assignedOfficerId: number | null; assignedOfficerName?: string | null; description: string; locationText: string
  latitude: number; longitude: number; status: 'PENDING' | 'APPROVED' | 'REJECTED'
  reviewNotes: string | null; creditsAwarded: number; createdAt: string; evidence: Evidence[]
}
type Reward = { id: number; contributionId: number; credits: number; description: string; createdAt: string }
type CleanupHistoryEvent = { id: number; fromStatus: string | null; toStatus: string | null; changedByName: string | null; remarks: string | null; createdAt: string }

function getCategory(description: string) {
  const match = description.match(/^\[Cleanup details: category=([A-Z_]+); estimatedQuantity=([^;]+); unit=([^\]]+)\]\s*/)
  return { category: match?.[1] || 'OTHER', quantity: match?.[2] || '', unit: match?.[3] || '', narrative: description.replace(/^\[Cleanup details:[^\]]+\]\s*/, '') }
}

function statusClass(status: string) {
  return status === 'APPROVED' ? 'cleanup-status approved' : status === 'REJECTED' ? 'cleanup-status rejected' : 'cleanup-status pending'
}

function StatusBadge({ status }: { status: string }) {
  return <span className={statusClass(status)}><i />{status === 'PENDING' ? 'Awaiting verification' : status === 'APPROVED' ? 'Approved' : 'Needs another cleanup'}</span>
}

function useCleanupData() {
  const refreshKey = useBackendRefresh()
  const [contributions, setContributions] = useState<Contribution[]>([])
  const [rewards, setRewards] = useState<Reward[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const refresh = async () => {
    setLoading(true)
    setError('')
    try {
      const [contributionResponse, rewardResponse] = await Promise.all([cleanupApi.list(), cleanupApi.rewardHistory()])
      setContributions(contributionResponse.data?.data ?? [])
      setRewards(rewardResponse.data?.data ?? [])
    } catch (err) {
      setError(apiErrorMessage(err, 'Unable to load cleanup contributions and rewards.'))
    } finally { setLoading(false) }
  }
  useEffect(() => { void refresh() }, [refreshKey])
  return { contributions, rewards, loading, error, refresh, refreshKey }
}

export function CleanEarnCard() {
  const { contributions, rewards, loading, error } = useCleanupData()
  const approved = contributions.filter((item) => item.status === 'APPROVED').length
  const pending = contributions.filter((item) => item.status === 'PENDING').length
  const credits = rewards.reduce((total, reward) => total + Number(reward.credits || 0), 0)
  return <section className="clean-earn-card">
    <div className="clean-earn-hero">
      <div className="clean-earn-mark"><Leaf size={21} /></div>
      <div className="clean-earn-copy"><span className="clean-earn-kicker">COMMUNITY IMPACT</span><h2>Clean &amp; Earn</h2><p>Care for your lake, share the evidence, and earn credits after field verification.</p></div>
      <Link to="/app/cleanup/new" className="clean-earn-action"><ImagePlus size={17} />Submit a cleanup</Link>
    </div>
    {error && <div className="cleanup-inline-error" role="alert">{error}</div>}
    <div className="clean-earn-body">
      <div className="clean-earn-stats" aria-label="Cleanup and reward summary">
        <div><span>Available credits</span><strong>{loading || error ? '—' : credits.toLocaleString()}</strong><small>Only verified contributions count</small></div>
        <div><span>Approved cleanups</span><strong>{loading || error ? '—' : approved}</strong><small>Field officer verified</small></div>
        <div><span>Awaiting review</span><strong>{loading || error ? '—' : pending}</strong><small>In the verification queue</small></div>
      </div>
      <div className="clean-earn-recent">
        <div className="clean-earn-recent-head"><div><strong>Recent rewards</strong><small>Verified credit history</small></div><Link to="/app/rewards">View all <ArrowRight size={14} /></Link></div>
        {loading ? <div className="cleanup-skeleton compact" aria-label="Loading recent rewards"><i /><i /></div>
          : rewards.length ? rewards.slice(0, 3).map((reward) => <div className="reward-mini-row" key={reward.id}><span><Coins size={15} />Contribution #{reward.contributionId}</span><strong>+{reward.credits}</strong></div>)
            : <div className="clean-earn-empty">No credits yet. Submit a cleanup to get started.</div>}
      </div>
    </div>
    <div className="clean-earn-links"><Link to="/app/cleanups">My cleanup contributions <ArrowRight size={14} /></Link><Link to="/app/rewards">Rewards history <ArrowRight size={14} /></Link></div>
  </section>
}

export function CleanupReviewSummary() {
  const refreshKey = useBackendRefresh()
  const [pending, setPending] = useState<number | null>(null)
  const [error, setError] = useState('')
  useEffect(() => {
    cleanupApi.list().then((response) => setPending((response.data?.data ?? []).filter((item: Contribution) => item.status === 'PENDING').length))
      .catch((err) => setError(apiErrorMessage(err, 'Cleanup review count is unavailable.')))
  }, [refreshKey])
  return <section className="cleanup-officer-summary surface"><div className="cleanup-officer-icon"><ShieldCheck size={22} /></div><div className="cleanup-officer-copy"><span className="eyebrow">COMMUNITY VERIFICATION</span><h3>Cleanup review queue</h3><p>{error || (pending === null ? 'Loading pending contributions…' : `${pending} community ${pending === 1 ? 'cleanup is' : 'cleanups are'} awaiting your review.`)}</p></div><Link to="/app/cleanup-review" className="button-primary">Review submissions <ArrowRight size={15} /></Link></section>
}

export function CleanupSubmissionPage() {
  const navigate = useNavigate()
  const [category, setCategory] = useState('PLASTIC_WASTE')
  const [description, setDescription] = useState('')
  const [locationText, setLocationText] = useState('')
  const [latitude, setLatitude] = useState<number | null>(null)
  const [longitude, setLongitude] = useState<number | null>(null)
  const [locationConfirmed, setLocationConfirmed] = useState(false)
  const [nearbyRadius, setNearbyRadius] = useState(3)
  const [quantity, setQuantity] = useState('')
  const [unit, setUnit] = useState('bags')
  const [beforePhotos, setBeforePhotos] = useState<File[]>([])
  const [afterPhotos, setAfterPhotos] = useState<File[]>([])
  const [video, setVideo] = useState<File | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState<Contribution | null>(null)

  const submit = async (event: FormEvent) => {
    event.preventDefault(); setError('')
    if (!locationText.trim() || latitude === null || longitude === null || !locationConfirmed) { setError('Add a lake or location, select a map point, and confirm it.'); return }
    if (!beforePhotos.length || !afterPhotos.length) { setError('At least one before photo and one after photo are required.'); return }
    const details = `[Cleanup details: category=${category}; estimatedQuantity=${quantity || 'Not provided'}; unit=${unit}]\n${description.trim()}`
    if (details.length > 2000) { setError('The description and cleanup details must be 2,000 characters or fewer.'); return }
    const form = new FormData()
    form.append('contribution', new Blob([JSON.stringify({ description: details, category, locationText: locationText.trim(), latitude, longitude })], { type: 'application/json' }))
    beforePhotos.forEach((file) => form.append('beforePhotos', file))
    afterPhotos.forEach((file) => form.append('afterPhotos', file))
    if (video) form.append('video', video)
    setBusy(true)
    try {
      const response = await cleanupApi.submit(form)
      setSuccess(response.data?.data)
    } catch (err) { setError(apiErrorMessage(err, 'Your cleanup could not be submitted. Please try again.')) }
    finally { setBusy(false) }
  }

  if (success) return <div className="page-content cleanup-page">
    <section className="cleanup-success surface" role="status"><div className="cleanup-success-icon"><CheckCircle2 size={34} /></div><div className="eyebrow">SUBMISSION RECEIVED</div><h1>Thanks for caring for your lake.</h1><p>Cleanup #{success.id} is awaiting field officer verification. Credits are added only after your evidence is approved.</p><StatusBadge status="PENDING" /><div className="cleanup-success-actions"><Link className="button-primary" to="/app/cleanups">View my submissions <ArrowRight size={16} /></Link><button className="button-secondary" onClick={() => navigate('/app')}>Back to dashboard</button></div></section>
  </div>

  return <div className="page-content cleanup-page">
    <div className="section-title"><div><div className="eyebrow">COMMUNITY CLEANUP</div><h2>Submit a cleanup</h2><p>Share clear before-and-after evidence so a field officer can verify your work.</p></div><Link to="/app" className="button-secondary cleanup-back"><ArrowLeft size={15} />Dashboard</Link></div>
    {error && <div className="cleanup-alert error" role="alert">{error}</div>}
    <form className="surface cleanup-form" onSubmit={submit}>
      <div className="cleanup-form-intro"><span><HandHeart size={19} /></span><div><strong>A cleaner lake starts with one action.</strong><small>For ordinary litter and non-hazardous waste only. Do not handle chemicals, oil, batteries, medical waste, sharps, or unknown substances.</small><small>Report hazardous pollution through <Link to="/app/report">Pollution report</Link>; Authority will route it for trained response. Credits are awarded only after verification.</small></div></div>
      <div className="cleanup-form-grid">
        <label>Cleanup category<select required value={category} onChange={(event) => setCategory(event.target.value)}>{cleanupCategories.map((item) => <option value={item.value} key={item.value}>{item.label}</option>)}</select></label>
        <label>Estimated waste collected <span className="optional-label">Optional</span><div className="quantity-control"><input type="number" min="0" step="0.1" inputMode="decimal" value={quantity} onChange={(event) => setQuantity(event.target.value)} placeholder="e.g. 3" /><select aria-label="Waste quantity unit" value={unit} onChange={(event) => setUnit(event.target.value)}><option value="bags">bags</option><option value="kg">kg</option><option value="litres">litres</option><option value="items">items</option></select></div></label>
        <label className="cleanup-wide">Description<textarea required minLength={10} maxLength={1700} value={description} onChange={(event) => setDescription(event.target.value)} placeholder="Describe what you collected and how the area changed." rows={4} /><small>{description.length}/1,700 characters</small></label>
        <label className="cleanup-wide">Lake or location<input required maxLength={255} value={locationText} onChange={(event) => setLocationText(event.target.value)} placeholder="Lake name, embankment, or nearby landmark" /></label>
        <div className="cleanup-wide cleanup-map-field"><div className="cleanup-label">Select the cleanup location <span className="required-label">Required</span></div><p>Tap or click the map to place the cleanup point.</p><Suspense fallback={<div className="cleanup-map-loading" role="status"><LoaderCircle className="spin" size={18} />Loading map…</div>}><LocationPicker latitude={latitude} longitude={longitude} radiusKm={nearbyRadius} onRadiusChange={setNearbyRadius} onSelect={(lat, lng) => { setLatitude(lat); setLongitude(lng); setLocationConfirmed(false) }} onConfirm={() => setLocationConfirmed(true)} /></Suspense>
          <div className="cleanup-coordinates"><MapPin size={15} />{latitude !== null && longitude !== null ? <><span>{latitude.toFixed(6)}, {longitude.toFixed(6)}</span><a href={`https://www.openstreetmap.org/?mlat=${latitude}&mlon=${longitude}#map=17/${latitude}/${longitude}`} target="_blank" rel="noreferrer">Open map <ExternalLink size={12} /></a></> : <span>No point selected</span>}</div>
        </div>
        <div className="cleanup-upload-card"><MediaCapture label="Before cleanup · at least one photo" files={beforePhotos} onChange={setBeforePhotos} maxFiles={5} /></div>
        <div className="cleanup-upload-card"><MediaCapture label="After cleanup · at least one photo" files={afterPhotos} onChange={setAfterPhotos} maxFiles={5} /></div>
        <div className="cleanup-upload-card cleanup-wide"><MediaCapture label="Optional video evidence" files={video ? [video] : []} onChange={(files) => setVideo(files.find((file) => file.type.startsWith('video/')) ?? null)} multiple={false} allowPhoto={false} allowVideo maxFiles={1} /></div>
      </div>
      <div className="cleanup-submit-footer"><span><ShieldCheck size={16} />Your evidence is shared with authorized JalSetu staff for verification.</span><button type="submit" className="button-primary" disabled={busy}>{busy ? <><LoaderCircle className="spin" size={16} />Submitting…</> : <><Recycle size={16} />Submit for verification</>}</button></div>
    </form>
  </div>
}

function EvidenceFile({ item }: { item: Evidence }) {
  const [url, setUrl] = useState('')
  const [error, setError] = useState(false)
  useEffect(() => {
    let active = true
    let objectUrl = ''
    api.get(item.url, { responseType: 'blob' }).then((response) => {
      if (!active) return
      objectUrl = URL.createObjectURL(response.data)
      setUrl(objectUrl)
    }).catch(() => { if (active) setError(true) })
    return () => { active = false; if (objectUrl) URL.revokeObjectURL(objectUrl) }
  }, [item.url])
  if (error) return <span className="cleanup-evidence-error">Evidence could not be loaded.</span>
  if (!url) return <span className="cleanup-evidence-loading"><LoaderCircle className="spin" size={14} />Loading {item.stage.toLowerCase()} evidence…</span>
  return <a className="cleanup-evidence-link" href={url} target="_blank" rel="noreferrer" aria-label={`Open ${item.stage.toLowerCase()} evidence`}>
    {item.contentType.startsWith('video/') ? <video src={url} controls preload="metadata" /> : <img src={url} alt={`${item.stage.toLowerCase()} cleanup evidence`} />}
    <span>{item.stage === 'BEFORE' ? 'Before' : item.stage === 'AFTER' ? 'After' : 'Video'}<ExternalLink size={12} /></span>
  </a>
}

function EvidenceGallery({ contribution }: { contribution: Contribution }) {
  if (!contribution.evidence?.length) return <span className="cleanup-muted">No evidence attached.</span>
  return <div className="cleanup-evidence-gallery">{contribution.evidence.map((item) => <EvidenceFile key={item.id} item={item} />)}</div>
}

function CleanupHistoryTimeline({ events, loading, error, onRetry }: { events: CleanupHistoryEvent[]; loading: boolean; error: string; onRetry: () => void }) {
  return <div className="cleanup-history" aria-label="Contribution history">
    <strong>Contribution history</strong>
    {loading ? <span className="cleanup-muted" role="status">Loading history…</span>
      : error ? <div className="cleanup-history-error" role="alert">{error} <button type="button" onClick={onRetry}>Retry</button></div>
      : events.length ? <ol>{events.map((event) => <li key={event.id}><span className="cleanup-history-dot" /><div><strong>{event.remarks || `${event.fromStatus || 'Created'} → ${event.toStatus || 'Updated'}`}</strong><small>{event.toStatus ? event.toStatus.replaceAll('_', ' ') : 'Submitted'} · {event.changedByName || 'System'} · {new Date(event.createdAt).toLocaleString('en-IN')}</small></div></li>)}</ol>
        : <span className="cleanup-muted">No history has been recorded yet.</span>}
  </div>
}

export function MyCleanupsPage() {
  const { contributions, loading, error, refreshKey } = useCleanupData()
  const [historyById, setHistoryById] = useState<Record<number, CleanupHistoryEvent[]>>({})
  const [historyLoading, setHistoryLoading] = useState(false)
  const [historyError, setHistoryError] = useState('')
  const [historyRetry, setHistoryRetry] = useState(0)
  useEffect(() => {
    if (loading || !contributions.length) { setHistoryById({}); return }
    let current = true
    setHistoryLoading(true); setHistoryError('')
    Promise.all(contributions.map(async (item) => {
      const response = await cleanupApi.history(item.id)
      return [item.id, response.data?.data ?? []] as const
    })).then((rows) => { if (current) setHistoryById(Object.fromEntries(rows)) })
      .catch((err) => { if (current) setHistoryError(apiErrorMessage(err, 'Unable to load contribution history.')) })
      .finally(() => { if (current) setHistoryLoading(false) })
    return () => { current = false }
  }, [contributions, loading, refreshKey, historyRetry])
  return <div className="page-content cleanup-page">
    <div className="section-title"><div><div className="eyebrow">YOUR COMMUNITY IMPACT</div><h2>My cleanup contributions</h2><p>Track field verification, review notes, and credits for your cleanup work.</p></div><Link to="/app/cleanup/new" className="button-primary"><ImagePlus size={16} />Submit a cleanup</Link></div>
    {error && <div className="cleanup-alert error" role="alert">{error}</div>}
    {loading ? <div className="cleanup-card-list" aria-label="Loading cleanup contributions"><div className="cleanup-skeleton" /><div className="cleanup-skeleton" /></div>
      : error ? <div className="cleanup-empty surface"><span><ShieldCheck size={23} /></span><h3>Contributions are unavailable.</h3><p>Try again in a moment, or return to the dashboard.</p><Link to="/app" className="text-link">Back to dashboard <ArrowRight size={14} /></Link></div>
      : contributions.length ? <div className="cleanup-card-list">{contributions.map((item) => {
        const details = getCategory(item.description)
        return <article className="surface cleanup-contribution-card" key={item.id}>
          <div className="cleanup-contribution-head"><div><span className="cleanup-id">CLEANUP #{item.id}</span><h3>{cleanupCategories.find((category) => category.value === details.category)?.label ?? 'Community cleanup'}</h3><small>Submitted {new Date(item.createdAt).toLocaleString('en-IN')}</small></div><StatusBadge status={item.status} /></div>
          <div className="cleanup-meta-grid"><div><span>Location</span><strong>{item.locationText}</strong><small>{item.latitude.toFixed(5)}, {item.longitude.toFixed(5)}</small></div><div><span>Estimated quantity</span><strong>{details.quantity && details.quantity !== 'Not provided' ? `${details.quantity} ${details.unit}` : 'Not provided'}</strong></div><div><span>Credits earned</span><strong className={item.creditsAwarded > 0 ? 'credits-positive' : ''}>{item.creditsAwarded > 0 ? `+${item.creditsAwarded}` : '—'}</strong></div></div>
          <p className="cleanup-description">{details.narrative}</p>
          {item.reviewNotes && <div className={`cleanup-review-note ${item.status === 'REJECTED' ? 'rejected' : ''}`}><strong>Field officer remarks</strong><p>{item.reviewNotes}</p></div>}
          <CleanupHistoryTimeline events={historyById[item.id] ?? []} loading={historyLoading} error={historyError} onRetry={() => setHistoryRetry((count) => count + 1)} />
          <div className="cleanup-evidence-block"><strong>Submitted evidence</strong><EvidenceGallery contribution={item} /></div>
        </article>
      })}</div> : <div className="cleanup-empty surface"><span><Leaf size={25} /></span><h3>Your lake cleanup story starts here.</h3><p>Submit before-and-after photos of your cleanup. A field officer will verify the contribution before credits are added.</p><Link to="/app/cleanup/new" className="button-primary"><ImagePlus size={16} />Submit your first cleanup</Link></div>}
  </div>
}

export function RewardsHistoryPage() {
  const { contributions, rewards, loading, error } = useCleanupData()
  const total = rewards.reduce((sum, item) => sum + Number(item.credits || 0), 0)
  const statuses = new Map(contributions.map((item) => [item.id, item.status]))
  return <div className="page-content cleanup-page">
    <div className="section-title"><div><div className="eyebrow">COMMUNITY REWARDS</div><h2>Rewards history</h2><p>Credits recognize verified community cleanup work.</p></div><Link to="/app/cleanups" className="button-secondary">My cleanups <ArrowRight size={15} /></Link></div>
    <div className="rewards-summary surface"><div className="rewards-coin"><Coins size={25} /></div><div><span>TOTAL CREDITS EARNED</span><strong>{loading || error ? '—' : total.toLocaleString()}</strong></div><p><ShieldCheck size={16} />Credits are awarded only after field officer verification. Submitting a contribution does not add credits.</p></div>
    {error && <div className="cleanup-alert error" role="alert">{error}</div>}
    <section className="surface reward-history-panel"><div className="card-head"><div><h3>Credit transactions</h3><p>Each transaction links to its approved cleanup</p></div></div>
      {loading ? <div className="cleanup-skeleton" role="status" aria-label="Loading rewards history" />
        : error ? <div className="cleanup-empty compact-empty"><span><ShieldCheck size={22} /></span><h3>Rewards are unavailable.</h3><p>Try again in a moment.</p></div>
        : rewards.length ? <div className="table-scroll"><table className="cleanup-reward-table"><thead><tr><th>CONTRIBUTION</th><th>TRANSACTION DATE</th><th>APPROVAL STATUS</th><th>CREDITS</th></tr></thead><tbody>{rewards.map((item) => <tr key={item.id}><td><Link to="/app/cleanups">Cleanup #{item.contributionId}</Link><small>{item.description}</small></td><td>{new Date(item.createdAt).toLocaleString('en-IN')}</td><td><StatusBadge status={statuses.get(item.contributionId) ?? 'APPROVED'} /></td><td className="credits-positive">+{item.credits}</td></tr>)}</tbody></table></div>
          : <div className="cleanup-empty compact-empty"><span><Coins size={22} /></span><h3>No reward transactions yet</h3><p>Once an officer approves a cleanup contribution, its credits will appear here.</p><Link to="/app/cleanup/new" className="text-link">Submit a cleanup <ArrowRight size={14} /></Link></div>}
    </section>
  </div>
}

export function CleanupReviewPage() {
  const refreshKey = useBackendRefresh()
  const role = getStoredUser()?.role
  const [items, setItems] = useState<Contribution[]>([])
  const [officers, setOfficers] = useState<{ id: number; fullName: string }[]>([])
  const [assignment, setAssignment] = useState<Record<number, string>>({})
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reviewTarget, setReviewTarget] = useState<{ item: Contribution; status: 'APPROVED' | 'REJECTED' } | null>(null)
  const [reviewNotes, setReviewNotes] = useState('')
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')

  const loadQueue = async () => {
    setLoading(true); setError('')
    try { const response = await cleanupApi.list(); setItems(response.data?.data ?? []) }
    catch (err) { setError(apiErrorMessage(err, 'Unable to load cleanup verification queue.')) }
    finally { setLoading(false) }
  }
  useEffect(() => {
    if (role === 'FIELD_OFFICER' || role === 'ADMIN') void loadQueue(); else setLoading(false)
    if (role === 'ADMIN') userApi.officers().then((response) => setOfficers(response.data?.data ?? [])).catch(() => {})
  }, [role, refreshKey])
  const pending = items.filter((item) => item.status === 'PENDING')

  const openReview = (item: Contribution, status: 'APPROVED' | 'REJECTED') => {
    setReviewNotes(''); setMessage(''); setError(''); setReviewTarget({ item, status })
  }
  const confirmReview = async () => {
    if (!reviewTarget) return
    if (reviewTarget.status === 'REJECTED' && !reviewNotes.trim()) { setError('Add a rejection reason before confirming.'); return }
    setBusy(true); setError('')
    try {
      await cleanupApi.review(reviewTarget.item.id, { status: reviewTarget.status, reviewNotes: reviewNotes.trim() || undefined })
      setMessage(`Cleanup #${reviewTarget.item.id} ${reviewTarget.status === 'APPROVED' ? 'approved' : 'rejected'} successfully.`)
      setReviewTarget(null)
      await loadQueue()
    } catch (err) { setError(apiErrorMessage(err, 'The review could not be saved. Please retry.')) }
    finally { setBusy(false) }
  }

  if (role !== 'FIELD_OFFICER' && role !== 'ADMIN') return <div className="page-content cleanup-page"><div className="cleanup-alert error" role="alert">The cleanup review queue is only available to authorized staff.</div></div>
  return <div className="page-content cleanup-page">
    <div className="section-title"><div><div className="eyebrow">{role === 'ADMIN' ? 'ASSIGNMENT & OVERSIGHT' : 'FIELD VERIFICATION'}</div><h2>Cleanup review queue</h2><p>Review evidence submitted by community members and record a clear decision.</p></div><button className="button-secondary" onClick={() => void loadQueue()} disabled={loading}><LoaderCircle className={loading ? 'spin' : ''} size={15} />Refresh queue</button></div>
    {error && <div className="cleanup-alert error" role="alert">{error}</div>}{message && <div className="cleanup-alert success" role="status"><CheckCircle2 size={16} />{message}</div>}
    <div className="cleanup-review-count"><span><ShieldCheck size={16} />Awaiting verification</span><strong>{loading ? '—' : pending.length}</strong></div>
    {loading ? <div className="cleanup-card-list" aria-label="Loading review queue"><div className="cleanup-skeleton" /><div className="cleanup-skeleton" /></div>
      : pending.length ? <div className="cleanup-card-list">{pending.map((item) => {
        const details = getCategory(item.description)
        return <article className="surface cleanup-review-card" key={item.id}>
          <div className="cleanup-contribution-head"><div><span className="cleanup-id">CLEANUP #{item.id}</span><h3>{item.citizenName}</h3><small>Submitted {new Date(item.createdAt).toLocaleString('en-IN')}</small></div><StatusBadge status={item.status} /></div>
          <div className="cleanup-meta-grid"><div><span>Cleanup type</span><strong>{cleanupCategories.find((category) => category.value === details.category)?.label ?? 'Community cleanup'}</strong></div><div><span>Location</span><strong>{item.locationText}</strong><small>{item.latitude.toFixed(5)}, {item.longitude.toFixed(5)} · <a href={`https://www.openstreetmap.org/?mlat=${item.latitude}&mlon=${item.longitude}#map=17/${item.latitude}/${item.longitude}`} target="_blank" rel="noreferrer">View map</a></small></div><div><span>Estimated quantity</span><strong>{details.quantity && details.quantity !== 'Not provided' ? `${details.quantity} ${details.unit}` : 'Not provided'}</strong></div></div>
          {role === 'ADMIN' && <div className="cleanup-meta-grid"><label>Assigned field officer<select value={assignment[item.id] ?? String(item.assignedOfficerId ?? '')} onChange={(event) => setAssignment((current) => ({ ...current, [item.id]: event.target.value }))}><option value="">Unassigned</option>{officers.map((officer) => <option key={officer.id} value={officer.id}>{officer.fullName}</option>)}</select></label><button className="button-secondary" disabled={!assignment[item.id] || String(item.assignedOfficerId ?? '') === assignment[item.id]} onClick={() => cleanupApi.assign(item.id, Number(assignment[item.id])).then((response) => { setItems((current) => current.map((row) => row.id === item.id ? response.data?.data : row)); setMessage(`Cleanup #${item.id} assigned.`) }).catch((err) => setError(apiErrorMessage(err, 'Assignment could not be saved.')))}>Assign officer</button></div>}
          <p className="cleanup-description">{details.narrative}</p>
          <div className="cleanup-evidence-block"><strong>Before and after evidence</strong><EvidenceGallery contribution={item} /></div>
          <div className="cleanup-review-actions"><button className="cleanup-reject-button" onClick={() => openReview(item, 'REJECTED')}>Reject</button><button className="cleanup-approve-button" onClick={() => openReview(item, 'APPROVED')}><BadgeCheck size={16} />Approve &amp; award credits</button></div>
        </article>
      })}</div> : <div className="cleanup-empty surface"><span><CheckCircle2 size={24} /></span><h3>The review queue is clear.</h3><p>New community cleanup submissions will appear here.</p></div>}
    {!loading && items.some((item) => item.status !== 'PENDING') && <section className="surface cleanup-recent-reviews"><div className="card-head"><div><h3>Recently reviewed</h3><p>Latest decisions from your field team</p></div></div><div className="cleanup-reviewed-list">{items.filter((item) => item.status !== 'PENDING').slice(0, 5).map((item) => <div className="cleanup-reviewed-row" key={item.id}><div><strong>Cleanup #{item.id} · {item.citizenName}</strong><small>{new Date(item.createdAt).toLocaleDateString('en-IN')}{item.reviewNotes ? ` · ${item.reviewNotes}` : ''}</small></div><StatusBadge status={item.status} /></div>)}</div></section>}

    {reviewTarget && <div className="cleanup-modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget && !busy) setReviewTarget(null) }}><section className="cleanup-review-dialog surface" role="dialog" aria-modal="true" aria-labelledby="cleanup-review-dialog-title">
      <button className="cleanup-modal-close" onClick={() => setReviewTarget(null)} aria-label="Close review dialog" disabled={busy}><X size={18} /></button>
      <div className={`cleanup-dialog-icon ${reviewTarget.status.toLowerCase()}`}>{reviewTarget.status === 'APPROVED' ? <BadgeCheck size={22} /> : <ShieldCheck size={22} />}</div>
      <h3 id="cleanup-review-dialog-title">{reviewTarget.status === 'APPROVED' ? 'Approve this cleanup?' : 'Reject this cleanup?'}</h3>
      <p>{reviewTarget.status === 'APPROVED' ? 'This confirms the cleanup evidence and awards 100 credits to the contributor.' : 'Explain what needs attention so the contributor understands this decision.'}</p>
      <label className="cleanup-review-notes">{reviewTarget.status === 'REJECTED' ? 'Rejection reason (required)' : 'Review remarks (optional)'}<textarea autoFocus={reviewTarget.status === 'REJECTED'} required={reviewTarget.status === 'REJECTED'} maxLength={1000} value={reviewNotes} onChange={(event) => setReviewNotes(event.target.value)} placeholder={reviewTarget.status === 'REJECTED' ? 'Describe what could not be verified…' : 'Add a short verification note…'} /></label>
      {error && <div className="cleanup-alert error" role="alert">{error}</div>}
      <div className="cleanup-dialog-actions"><button className="button-secondary" onClick={() => setReviewTarget(null)} disabled={busy}>Cancel</button><button className={reviewTarget.status === 'APPROVED' ? 'cleanup-approve-button' : 'cleanup-reject-button'} onClick={() => void confirmReview()} disabled={busy || (reviewTarget.status === 'REJECTED' && !reviewNotes.trim())}>{busy ? <LoaderCircle className="spin" size={16} /> : reviewTarget.status === 'APPROVED' ? <BadgeCheck size={16} /> : <X size={16} />}{busy ? 'Saving…' : reviewTarget.status === 'APPROVED' ? 'Confirm approval' : 'Confirm rejection'}</button></div>
    </section></div>}
  </div>
}
