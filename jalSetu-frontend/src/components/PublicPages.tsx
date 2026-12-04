import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { ArrowDown, ArrowRight, ArrowUpRight, Check, Droplets, Eye, EyeOff, Leaf, MapPin, Menu, ShieldCheck, Sparkles, Waves, X } from 'lucide-react'
import { authApi, dashboardApi, getStoredUser, saveAuth } from '../api'

function dashboardPath(role?: string) {
  if (role === 'FIELD_OFFICER') return '/field-officer/dashboard'
  if (role === 'ADMIN') return '/authority/dashboard'
  return '/community/dashboard'
}

const features = [
  { icon: Sparkles, title: 'Hotspot prioritization', text: 'Use reported incidents and verified records to help teams prioritize where to investigate next.' },
  { icon: MapPin, title: 'GIS-powered monitoring', text: 'Bring reports, waterbodies and field activity into one geographic view.' },
  { icon: Waves, title: 'Community-powered reporting', text: 'Make it easy for residents to share observations that help teams respond.' },
  { icon: Droplets, title: 'Water quality analytics', text: 'Track sampling history and understand environmental indicators over time.' },
  { icon: ShieldCheck, title: 'Inspection management', text: 'Coordinate field verification, assignments and follow-up actions.' },
  { icon: Leaf, title: 'Impact with integrity', text: 'Measure response activity transparently, without overstating environmental change.' },
]

export function LandingPage() {
  const [menu, setMenu] = useState(false)
  const [kpis, setKpis] = useState({
    monitoredWaterBodies: '—',
    pollutionReports: '—',
    inspectionsVerified: '—',
    issuesResolved: '—',
  })
  const [metricsStatus, setMetricsStatus] = useState<'loading' | 'live' | 'unavailable'>('loading')

  useEffect(() => {
    dashboardApi.overview().then((res) => {
      const d = res.data?.data
      if (d) {
        setKpis({
          monitoredWaterBodies: d.totalWaterBodies == null ? '—' : String(d.totalWaterBodies).padStart(2, '0'),
          pollutionReports: String(d.totalReports ?? '—'),
          inspectionsVerified: String(d.completedInspections ?? '—'),
          issuesResolved: String(d.resolvedReports ?? '—'),
        })
        setMetricsStatus('live')
      } else {
        setMetricsStatus('unavailable')
      }
    }).catch(() => { setMetricsStatus('unavailable') })
  }, [])

  return (
    <main className="landing">
      <header className="landing-nav">
        <Link to="/" className="brand-lockup">
          <span className="brand-mark"><Waves size={21} /></span>
          <span><strong>JalSetu<span>AI</span></strong><small>LAKE INTELLIGENCE</small></span>
        </Link>
        <nav className={menu ? 'landing-links open' : 'landing-links'}>
          <a href="#about" onClick={() => setMenu(false)}>About</a>
          <a href="#how-it-works" onClick={() => setMenu(false)}>How it works</a>
          <a href="#monitoring" onClick={() => setMenu(false)}>Live monitoring</a>
          <a href="#features" onClick={() => setMenu(false)}>Platform</a>
        </nav>
        <div className="landing-actions">
          <Link to="/login" className="landing-login">Log in</Link>
          <Link to="/app" className="button-primary nav-cta">Open dashboard <ArrowUpRight size={15} /></Link>
        </div>
        <button className="landing-menu" onClick={() => setMenu(!menu)} aria-label="Toggle menu">{menu ? <X /> : <Menu />}</button>
      </header>

      <section className="hero">
        <div className="hero-image" />
        <div className="hero-grid" />
        <div className="hero-content">
          <span className="hero-kicker"><span className="pulse-dot" />A smarter way to care for Bhopal’s lakes</span>
          <h1>Protecting our lakes.<br /><em>Empowering</em> smarter action.</h1>
          <p>One connected network for lake monitoring, community reports and coordinated environmental response.</p>
          <div className="hero-buttons">
            <Link className="button-bright" to="/app/map">Explore live map <ArrowRight size={16} /></Link>
            <Link className="button-glass" to="/app/report"><PlusIcon />Report pollution</Link>
          </div>
          <div className="hero-trust">
            <div className="trust-avatars"><i>BS</i><i>AM</i><i>PS</i><b>+</b></div>
            <span>Built for communities &amp; environmental teams</span>
          </div>
        </div>
        <div className="hero-floating">
          <div className="float-head"><span className="live-pulse" />REGIONAL PULSE <span className="float-demo">{metricsStatus === 'live' ? 'LIVE DATA' : metricsStatus === 'loading' ? 'CONNECTING' : 'UNAVAILABLE'}</span></div>
          <strong>{kpis.monitoredWaterBodies} <small>waterbodies</small></strong>
          <div className="float-divider" />
          <div className="float-bottom"><span><i />{metricsStatus === 'live' ? 'Backend connected' : metricsStatus === 'loading' ? 'Loading platform data' : 'Platform data unavailable'}</span><span>Bhopal, IN</span></div>
        </div>
        <div className="hero-coordinate">23°15&apos;N&nbsp; 77°25&apos;E <span>BHOPAL REGION</span></div>
        <div className="hero-scroll"><span>SCROLL TO EXPLORE</span><ArrowDown size={14} /></div>
      </section>

      <section className="impact-strip">
        <div className="impact-label"><span className="eyebrow">THE NETWORK AT A GLANCE</span><strong>Designed for action.<br />Transparent by default.</strong></div>
        {[
          [kpis.monitoredWaterBodies, 'Waterbodies monitored'],
          [kpis.pollutionReports, 'Community reports'],
          [kpis.inspectionsVerified, 'Inspections verified'],
          [kpis.issuesResolved, 'Issues resolved'],
        ].map((x) => (
          <div className="impact-stat" key={x[1]}>
            <strong>{x[0]}</strong><span>{x[1]}</span><small>PLATFORM DATA</small>
          </div>
        ))}
      </section>

      <section className="how-section" id="how-it-works">
        <div className="section-title centered-title">
          <span className="eyebrow">FROM SIGNAL TO SOLUTION</span>
          <h2>Good information moves<br />the right people to act.</h2>
          <p>A simple, accountable loop connects what communities see to what teams can do.</p>
        </div>
        <div className="steps-row">
          {[
            ['01', 'Report', 'A resident shares an observation with location and context.'],
            ['02', 'Analyse', 'Signals are organized to help teams see patterns and prioritize.'],
            ['03', 'Verify', 'Field officers investigate and record what they find.'],
            ['04', 'Take action', 'Authorities coordinate follow-up and track the outcome.'],
          ].map((s, i) => (
            <article className="step-card" key={s[1]}>
              <div className="step-top"><span>{s[0]}</span>{i < 3 && <div className="step-line" />}</div>
              <h3>{s[1]}</h3><p>{s[2]}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="monitor-section" id="monitoring">
        <div className="monitor-copy">
          <span className="eyebrow">A CLEARER VIEW OF BHOPAL</span>
          <h2>See the signals.<br /><span>Connect the response.</span></h2>
          <p>Explore an illustrative monitoring map that brings community observations, sampling locations and inspection priorities into one shared picture.</p>
          <ul>
            <li><Check size={16} />Location-aware community reports</li>
            <li><Check size={16} />Field activity at a glance</li>
            <li><Check size={16} />Clearly labelled simulated layers</li>
          </ul>
          <Link to="/app/map" className="text-link">Explore the monitoring map <ArrowRight size={15} /></Link>
        </div>
        <div className="monitor-visual">
          <div className="monitor-map-backdrop">
            <div className="map-water water-one" /><div className="map-water water-two" />
            <div className="map-road road-one" /><div className="map-road road-two" /><div className="map-road road-three" />
            <span className="map-label label-upper">UPPER LAKE</span>
            <span className="map-label label-lower">LOWER LAKE</span>
            <span className="map-marker marker-a"><i /></span>
            <span className="map-marker marker-b"><i /></span>
            <span className="map-marker marker-c"><i /></span>
            <div className="map-card-float"><span className="pulse-dot" />DEMO GIS LAYER<small>Simulated report location</small></div>
          </div>
          <span className="visual-caption">Illustrative view · No verified pollution sources shown</span>
        </div>
      </section>

      <section className="features-section" id="features">
        <div className="section-title">
          <span className="eyebrow">ONE NETWORK. SHARED PURPOSE.</span>
          <h2>Built for the full picture.</h2>
          <p>From the first citizen observation to the last field follow-up, every part of lake response has a place.</p>
        </div>
        <div className="feature-grid">
          {features.map((f) => {
            const Icon = f.icon
            return (
              <article className="feature-card" key={f.title}>
                <span className="feature-icon"><Icon size={19} /></span>
                <h3>{f.title}</h3><p>{f.text}</p>
                <ArrowUpRight size={15} className="feature-arrow" />
              </article>
            )
          })}
        </div>
      </section>

      <section className="about-section" id="about">
        <div className="about-mark"><div className="about-mark-ring"><Waves size={39} /></div><span>JAL · SETU · AI</span></div>
        <div className="about-copy">
          <span className="eyebrow">A SHARED MISSION FOR BHOPAL</span>
          <h2>Environmental care works better when everyone is connected.</h2>
          <p>JalSetu AI is an intelligent lake pollution prevention and response network. It brings public participation, field verification and authority workflows together — with clear boundaries between reported signals and confirmed evidence.</p>
          <Link to="/app" className="text-link">Explore the platform <ArrowRight size={15} /></Link>
        </div>
      </section>

      <section className="closing-cta">
        <div><span className="eyebrow">BETTER SIGNALS. MORE CONNECTED ACTION.</span><h2>Help keep Bhopal’s lakes<br />in the picture.</h2></div>
        <div className="closing-buttons">
          <Link to="/app/report" className="button-bright">Report an observation <ArrowRight size={16} /></Link>
          <Link to="/app" className="button-glass">Explore the platform</Link>
        </div>
        <div className="closing-orb" />
      </section>

      <footer className="landing-footer">
        <Link to="/" className="brand-lockup"><span className="brand-mark"><Waves size={20} /></span><span><strong>JalSetu<span>AI</span></strong><small>LAKE INTELLIGENCE</small></span></Link>
        <div className="footer-note">A platform for lake monitoring &amp; environmental response.</div>
        <div className="footer-links"><a href="#about">About</a><a href="#features">Platform</a><Link to="/login">Sign in</Link><Link to="/app">Dashboard</Link></div>
        <small className="footer-copy">© 2025 JalSetu AI · Bhopal Lake Monitoring &amp; Response Platform.</small>
      </footer>
    </main>
  )
}

function PlusIcon() { return <span className="plus-circle">+</span> }

export function AuthPage({ mode }: { mode: 'login' | 'register' | 'forgot' | 'reset' }) {
  const [show, setShow] = useState(false)
  const [submitted, setSubmitted] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [accountType, setAccountType] = useState('Citizen')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [recoveryMessage, setRecoveryMessage] = useState('')
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const [resetToken, setResetToken] = useState(searchParams.get('token') || '')

  const heading = mode === 'login' ? 'Welcome back' : mode === 'register' ? 'Join the network' : mode === 'reset' ? 'Choose a new password' : 'Reset your password'
  const subtitle = mode === 'login' ? 'Sign in to continue your work for Bhopal’s lakes.' : mode === 'register' ? 'Create your account and help make a difference.' : mode === 'reset' ? 'Use the secure reset token from your reset link.' : 'Recover access to your JalSetu account.'

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    setError('')
    if ((mode === 'register' || mode === 'reset') && password !== confirmPassword) {
      setError('Passwords do not match')
      return
    }
    setLoading(true)
    try {
      if (mode === 'login') {
        const res = await authApi.login({ email, password })
        saveAuth(res.data.data)
        setSubmitted(true)
        setTimeout(() => navigate(dashboardPath(getStoredUser()?.role), { replace: true }), 600)
      } else if (mode === 'register') {
        const res = await authApi.register({
          fullName,
          email,
          phone: phone || undefined,
          password,
          role: 'CITIZEN',
        })
        saveAuth(res.data.data)
        setSubmitted(true)
        setTimeout(() => navigate(dashboardPath(getStoredUser()?.role), { replace: true }), 600)
      } else if (mode === 'reset') {
        await authApi.resetPassword({ token: resetToken, newPassword: password })
        setSubmitted(true)
      } else {
        const response = await authApi.forgotPassword({ email })
        setRecoveryMessage(response.data?.data?.message || 'Password recovery is unavailable. Contact a system administrator.')
        setSubmitted(true)
      }
    } catch (err: any) {
      setError(err.response?.data?.message || 'Unable to connect to authentication service.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <main className="auth-layout">
      <aside className="auth-art">
        <Link to="/" className="brand-lockup"><span className="brand-mark"><Waves size={21} /></span><span><strong>JalSetu<span>AI</span></strong><small>LAKE INTELLIGENCE</small></span></Link>
        <div className="auth-art-content">
          <span className="eyebrow">A SHARED MISSION FOR BHOPAL</span>
          <h2>Every signal<br />can spark <em>action.</em></h2>
          <p>Connect with a growing network of citizens and environmental teams working together for healthier lakes.</p>
          <div className="auth-quote"><span>“</span><strong>Local knowledge. Clear signals.<br />Coordinated action.</strong><small>THE JALSETU APPROACH</small></div>
        </div>
        <div className="auth-art-bg"><div className="art-lake" /><div className="art-rings" /></div>
        <span className="auth-art-foot">BHOPAL REGION · INDIA</span>
      </aside>

      <section className="auth-main">
        <Link to="/" className="auth-back">← <span>Back to home</span></Link>
        <div className="auth-form-wrap">
          <span className="eyebrow">{mode === 'register' ? 'GET STARTED' : mode === 'forgot' ? 'ACCOUNT RECOVERY' : 'AUTHORITY & COMMUNITY PORTAL'}</span>
          <h1>{heading}</h1>
          <p>{subtitle}</p>
          {submitted ? (
            <div className="success-state">
              <span><Check size={20} /></span>
              <strong>{mode === 'forgot' ? 'Password recovery unavailable' : mode === 'reset' ? 'Password updated' : 'You’re all set'}</strong>
              <p>{mode === 'forgot' ? recoveryMessage : mode === 'reset' ? 'Your password has been updated. Sign in with your new password.' : 'Authentication successful. Redirecting to your workspace…'}</p>
              <Link to={mode === 'reset' || mode === 'forgot' ? '/login' : '/app'} className="button-primary">{mode === 'reset' || mode === 'forgot' ? 'Back to sign in' : 'Continue to dashboard'} <ArrowRight size={15} /></Link>
            </div>
          ) : (
            <form className="auth-form" onSubmit={handleSubmit}>
              {error && <div className="demo-banner" style={{ marginBottom: 12, background: '#fef2f2', color: '#991b1b', borderColor: '#fecaca' }}><span>{error}</span></div>}
              {mode === 'register' && (
                <label>Full name<input required placeholder="Your name" autoComplete="name" value={fullName} onChange={(e) => setFullName(e.target.value)} /></label>
              )}
              {mode !== 'reset' && <label>Email address<input required type="email" placeholder="you@example.com" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} /></label>}
              {mode === 'reset' && <label>Reset token<input required value={resetToken} onChange={(e) => setResetToken(e.target.value)} aria-label="Password reset token" /></label>}
              {mode === 'register' && (
                <>
                  <label>Phone number<input required type="tel" placeholder="+91 00000 00000" autoComplete="tel" value={phone} onChange={(e) => setPhone(e.target.value)} /></label>
                  <label>Account type
                    <select value={accountType} onChange={(e) => setAccountType(e.target.value)}>
                      <option>Citizen</option>
                    </select>
                  </label>
                </>
              )}
              {mode !== 'forgot' && (
                <label>Password
                  <div className="password-input">
                    <input required type={show ? 'text' : 'password'} placeholder="At least 8 characters" minLength={8} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} value={password} onChange={(e) => setPassword(e.target.value)} />
                    <button type="button" onClick={() => setShow(!show)} aria-label={show ? 'Hide password' : 'Show password'}>{show ? <EyeOff size={17} /> : <Eye size={17} />}</button>
                  </div>
                </label>
              )}
              {(mode === 'register' || mode === 'reset') && (
                <label>Confirm password<input required type="password" placeholder="Re-enter your password" minLength={8} value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} /></label>
              )}
              {mode === 'login' && <Link className="forgot-link" to="/forgot-password">Forgot password?</Link>}
              <button type="submit" className="button-primary auth-submit" disabled={loading}>
                {loading ? 'Please wait…' : mode === 'login' ? 'Sign in' : mode === 'register' ? 'Create account' : mode === 'reset' ? 'Update password' : 'Request password help'}
                <ArrowRight size={16} />
              </button>
              <div className="auth-divider"><span>OR</span></div>
              <div className="demo-signin"><Sparkles size={15} /><span>JALSETU AUTHENTICATION</span><small>Sign in with an account provisioned for your role.</small></div>
            </form>
          )}
          {mode === 'login' ? (
            <div className="auth-switch">Don&apos;t have an account? <Link to="/register">Register</Link></div>
          ) : mode === 'register' ? (
            <div className="auth-switch">Already have an account? <Link to="/login">Sign in</Link></div>
          ) : (
            <div className="auth-switch">Remembered your password? <Link to="/login">Back to sign in</Link></div>
          )}
          <div className="auth-privacy"><ShieldCheck size={14} />Your information is handled responsibly.</div>
        </div>
        <div className="auth-footer">© 2025 JalSetu AI <span>·</span> Bhopal, India</div>
      </section>
    </main>
  )
}
