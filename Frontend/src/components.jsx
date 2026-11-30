import { createContext, useCallback, useContext, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { useAuth } from './AuthContext'
import { STATUSES, label } from './api'

export function Navbar() {
  const { user, logout } = useAuth()
  const initials = user?.name?.split(' ').map((w) => w[0]).slice(0, 2).join('').toUpperCase()
  const roleLabel = {
    ADMIN: 'Admin',
    WARDEN: 'Warden',
    STUDENT: 'Student'
  }[user?.role] || user?.role || ''

  const homePath = user?.role === 'STUDENT' ? '/student' : '/admin'

  return (
    <header className="nav">
      <div className="row" style={{ gap: '24px' }}>
        <Link to="/" className="brand"><span className="door" aria-hidden="true" />HostelHub</Link>
        {user && (
          <nav className="nav-links" style={{ display: 'flex', gap: '16px', alignItems: 'center' }}>
            <Link to={homePath} style={{ color: '#fff', textDecoration: 'none', fontWeight: 600, fontSize: '14px' }}>Complaints</Link>
            <Link to="/groups" style={{ color: '#fff', textDecoration: 'none', fontWeight: 600, fontSize: '14px' }}>Groups</Link>
            <Link to="/announcements" style={{ color: '#fff', textDecoration: 'none', fontWeight: 600, fontSize: '14px' }}>Announcements</Link>
            <Link to="/chat" style={{ color: '#fff', textDecoration: 'none', fontWeight: 600, fontSize: '14px' }}>Messages</Link>
          </nav>
        )}
      </div>
      {user && (
        <div className="nav-right">
          <Link to="/profile" style={{ textDecoration: 'none', color: 'inherit' }} title="View Profile">
            <span className="chip" style={{ cursor: 'pointer' }}><i>{initials}</i>{user.name}<small>{roleLabel}</small></span>
          </Link>
          <button className="btn ghost sm" onClick={logout}>Log out</button>
        </div>
      )}
    </header>
  )
}

export function ProtectedRoute({ role, roles, children }) {
  const { user } = useAuth()
  if (!user) return <Navigate to="/login" replace />
  const allowed = roles || (role ? [role] : null)
  if (allowed && !allowed.includes(user.role)) {
    return <Navigate to={user.role === 'STUDENT' ? '/student' : '/admin'} replace />
  }
  return children
}

// Brass door-number plate: the visual signature of the app
export const Plate = ({ room }) => <span className="plate">{room || '—'}</span>

export const StatusBadge = ({ status }) => <span className={`badge ${status}`}><i />{label(status)}</span>

export const PriorityBadge = ({ priority }) => {
  const p = priority || 'NORMAL'
  const colors = {
    URGENT: { bg: '#FFD6D6', color: 'var(--bad)' },
    HIGH: { bg: '#FFF1D6', color: 'var(--warn)' },
    NORMAL: { bg: '#E4E8FF', color: 'var(--blue-d)' },
    LOW: { bg: '#EAEBFA', color: 'var(--mut)' }
  }[p] || { bg: '#E4E8FF', color: 'var(--blue-d)' }

  return (
    <span className="badge" style={{ background: colors.bg, color: colors.color }}>
      <i />{p}
    </span>
  )
}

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
