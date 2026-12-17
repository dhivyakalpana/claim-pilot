import { useCallback, useEffect, useState } from 'react'
import { api, auth } from './api.js'

const STEPS = ['INTAKE', 'COVERAGE', 'FRAUD', 'VALUATION', 'DECISION']
const money = (v) => (v == null ? '—' : Number(v).toLocaleString(undefined, { style: 'currency', currency: 'USD' }))

export default function App() {
  const [user, setUser] = useState(() => {
    try { return JSON.parse(sessionStorage.getItem('cp_user')) } catch { return null }
  })
  const login = (u) => { auth.set(u.token); sessionStorage.setItem('cp_user', JSON.stringify(u)); setUser(u) }
  const logout = () => { auth.set(''); sessionStorage.removeItem('cp_user'); setUser(null) }
  return user ? <Dashboard user={user} onLogout={logout} /> : <Login onLogin={login} />
}

function Login({ onLogin }) {
  const [mode, setMode] = useState('login')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const submit = async (e) => {
    e.preventDefault(); setError('')
    try { onLogin(await (mode === 'login' ? api.login : api.register)(username, password)) }
    catch (err) { setError(err.message) }
  }
  return (
    <div className="center">
      <form className="card narrow" onSubmit={submit}>
        <h1>ClaimPilot</h1>
        <p className="muted">AI-assisted insurance claims</p>
        <label>Username<input value={username} onChange={(e) => setUsername(e.target.value)} required /></label>
        <label>Password<input type="password" minLength={mode === 'register' ? 8 : 1} value={password} onChange={(e) => setPassword(e.target.value)} required /></label>
        <button>{mode === 'login' ? 'Sign in' : 'Create claimant account'}</button>
        <a href="#" onClick={(e) => { e.preventDefault(); setMode(mode === 'login' ? 'register' : 'login') }}>
          {mode === 'login' ? 'New here? Create an account' : 'Have an account? Sign in'}
        </a>
        {error && <p className="error">{error}</p>}
      </form>
    </div>
  )
}

function Dashboard({ user, onLogout }) {
  const staff = user.role === 'ADJUSTER' || user.role === 'ADMIN'
  const [claims, setClaims] = useState([])
  const [selected, setSelected] = useState(null)
  const [detail, setDetail] = useState(null)
  const [error, setError] = useState('')

  const upsert = useCallback((c) => setClaims((prev) => [c, ...prev.filter((x) => x.id !== c.id)]
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt))), [])

  useEffect(() => {
    api.claims().then(setClaims).catch((e) => { if (e.status === 401) onLogout(); else setError(e.message) })
    const es = new EventSource(api.streamUrl())
    es.addEventListener('claim', (ev) => upsert(JSON.parse(ev.data)))
    return () => es.close()
  }, [upsert])

  useEffect(() => {
    if (!selected) { setDetail(null); return }
    api.claim(selected).then(setDetail).catch((e) => setError(e.message))
  }, [selected, claims.find((c) => c.id === selected)?.updatedAt])

  return (
    <div className="app">
      <header>
        <h1>ClaimPilot</h1>
        <span>{user.username} <span className="badge">{user.role}</span> <button className="link" onClick={onLogout}>Sign out</button></span>
      </header>
      {error && <p className="error">{error}</p>}
      <div className="grid">
        <div>
          {!staff && <SubmitForm onSubmitted={(c) => { upsert(c); setSelected(c.id) }} />}
          <h3>{staff ? 'All claims' : 'My claims'}</h3>
          {claims.length === 0 && <p className="muted">No claims yet.</p>}
          {claims.map((c) => (
            <div key={c.id} className={'card claim' + (c.id === selected ? ' sel' : '')} onClick={() => setSelected(c.id)}>
              <div className="between"><strong>{c.policyNumber}</strong><Status s={c.status} /></div>
              <div className="muted">{money(c.claimedAmount)}{staff ? ` · ${c.claimant}` : ''}</div>
              <Progress status={c.status} />
            </div>
          ))}
        </div>
        <div>{detail ? <Detail c={detail} staff={staff} onChanged={(c) => { upsert(c); setSelected(c.id) }} setError={setError} /> : <p className="muted">Select a claim to see agent progress.</p>}</div>
      </div>
    </div>
  )
}

function SubmitForm({ onSubmitted }) {
  const [f, setF] = useState({ policyNumber: '', policyStartDate: '', claimedAmount: '', description: '' })
  const [error, setError] = useState('')
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })
  const submit = async (e) => {
    e.preventDefault(); setError('')
    try {
      onSubmitted(await api.submit({ ...f, policyStartDate: f.policyStartDate || null, claimedAmount: Number(f.claimedAmount) }))
      setF({ policyNumber: '', policyStartDate: '', claimedAmount: '', description: '' })
    } catch (err) { setError(err.message) }
  }
  return (
    <form className="card" onSubmit={submit}>
      <h3>Submit a claim</h3>
      <label>Policy number<input value={f.policyNumber} onChange={set('policyNumber')} required maxLength={50} /></label>
      <label>Policy start date<input type="date" value={f.policyStartDate} onChange={set('policyStartDate')} /></label>
      <label>Claimed amount<input type="number" min="0.01" step="0.01" value={f.claimedAmount} onChange={set('claimedAmount')} required /></label>
      <label>What happened? (include the date if you know it)
        <textarea rows={4} value={f.description} onChange={set('description')} required maxLength={4000} />
      </label>
      <button>Submit claim</button>
      {error && <p className="error">{error}</p>}
    </form>
  )
}

function Status({ s }) { return <span className={'status ' + s.toLowerCase()}>{s.replace('_', ' ')}</span> }

function Progress({ status }) {
  const idx = STEPS.indexOf(status)
  const done = idx === -1 ? (status === 'SUBMITTED' ? -1 : STEPS.length) : idx
  return (
    <div className="progress">
      {STEPS.map((s, i) => <span key={s} className={i < done ? 'done' : i === done ? 'active' : ''} title={s} />)}
    </div>
  )
}

function Detail({ c, staff, onChanged, setError }) {
  const [note, setNote] = useState('')
  const review = (approve) => async () => {
    try { onChanged(await api.review(c.id, approve, note)); setNote('') } catch (e) { setError(e.message) }
  }
  const ctx = c.context || {}
  return (
    <div className="card">
      <div className="between"><h3>{c.policyNumber}</h3><Status s={c.status} /></div>
      <p>{c.description}</p>
      {c.decision && (
        <div className="callout">
          <strong>{c.decision}</strong> · payable {money(c.payableAmount)}
          <p>{c.explanation}</p>
        </div>
      )}
      {staff && c.status === 'AWAITING_APPROVAL' && (
        <div className="callout">
          <strong>Human approval required</strong>
          <input placeholder="Note (optional)" value={note} onChange={(e) => setNote(e.target.value)} />
          <div className="row"><button onClick={review(true)}>Approve</button><button className="danger" onClick={review(false)}>Reject</button></div>
        </div>
      )}
      <h4>Agent results</h4>
      {STEPS.filter((s) => ctx[s.toLowerCase()]).map((s) => (
        <details key={s}><summary>{s}</summary><pre>{JSON.stringify(ctx[s.toLowerCase()], null, 2)}</pre></details>
      ))}
      <h4>Audit trail</h4>
      <ul className="audit">
        {(c.audit || []).map((a, i) => (
          <li key={i}><span className="muted">{new Date(a.at).toLocaleTimeString()}</span> <strong>{a.action}</strong> <span className="muted">({a.actor})</span>{a.detail ? ` — ${a.detail}` : ''}</li>
        ))}
      </ul>
    </div>
  )
}
