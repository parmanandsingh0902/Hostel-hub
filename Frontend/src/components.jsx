import { createContext, useCallback, useContext, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { useAuth } from './AuthContext'
import { STATUSES, label } from './api'

export function Navbar() {
  const { user, logout } = useAuth()
  const initials = user?.name?.split(' ').map((w) => w[0]).slice(0, 2).join('').toUpperCase()
  return (
    <header className="nav">
      <Link to="/" className="brand"><span className="door" aria-hidden="true" />HostelHub</Link>
      {user && (
        <div className="nav-right">
          <span className="chip"><i>{initials}</i>{user.name}<small>{user.role === 'ADMIN' ? 'Warden' : 'Student'}</small></span>
          <button className="btn ghost sm" onClick={logout}>Log out</button>
        </div>
      )}
    </header>
  )
}

export function ProtectedRoute({ role, children }) {
  const { user } = useAuth()
  if (!user) return <Navigate to="/login" replace />
  if (role && user.role !== role) return <Navigate to="/" replace />
  return children
}

// Brass door-number plate: the visual signature of the app
export const Plate = ({ room }) => <span className="plate">{room || '—'}</span>

export const StatusBadge = ({ status }) => <span className={`badge ${status}`}><i />{label(status)}</span>

// Pending -> Assigned -> In Progress -> Resolved -> Closed
export function Tracker({ status }) {
  const at = Math.max(0, STATUSES.indexOf(status))
  return (
    <ol className="tracker" style={{ '--p': `${(at / (STATUSES.length - 1)) * 100}%` }} aria-label={`Status: ${label(status)}`}>
      {STATUSES.map((s, i) => (
        <li key={s} className={i < at ? 'done' : i === at ? 'now' : ''}><span />{label(s)}</li>
      ))}
    </ol>
  )
}

export function AuthShell({ title, sub, children }) {
  return (
    <div className="auth-wrap">
      <aside className="auth-hero">
        <Plate room="204" />
        <h1>Fan stopped working?<br />Tell us once. Watch it get fixed.</h1>
        <p>Report hostel issues, follow every step, and know exactly who is on it.</p>
      </aside>
      <section className="auth-form">
        <h2>{title}</h2><p className="muted">{sub}</p>
        {children}
      </section>
    </div>
  )
}

export const Empty = ({ title, hint }) => <div className="empty"><b>{title}</b><span>{hint}</span></div>

const ToastCtx = createContext(() => {})
export const useToast = () => useContext(ToastCtx)
export function ToastProvider({ children }) {
  const [items, setItems] = useState([])
  const push = useCallback((msg, type = 'ok') => {
    const id = Math.random()
    setItems((x) => [...x, { id, msg, type }])
    setTimeout(() => setItems((x) => x.filter((t) => t.id !== id)), 3200)
  }, [])
  return (
    <ToastCtx.Provider value={push}>
      {children}
      <div className="toasts" role="status">{items.map((t) => <div key={t.id} className={`toast ${t.type}`}>{t.msg}</div>)}</div>
    </ToastCtx.Provider>
  )
}

export const fmt = (d) => (d ? new Date(d).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' }) : '-')
