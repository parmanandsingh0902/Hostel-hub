import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../AuthContext'
import { AuthShell } from '../components'

export default function Login() {
  const { login } = useAuth()
  const nav = useNavigate()
  const [f, setF] = useState({ email: '', password: '' })
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(e) {
    e.preventDefault()
    setErr(''); setBusy(true)
    try {
      const u = await login(f.email, f.password)
      nav(u.role === 'STUDENT' ? '/student' : '/admin')
    } catch (ex) { setErr(ex.message); setBusy(false) }
  }
  return (
    <AuthShell title="Welcome back" sub="Log in to see your complaints.">
      <form onSubmit={submit}>
        <label>Email<input type="email" required autoComplete="email" value={f.email} onChange={(e) => setF({ ...f, email: e.target.value })} /></label>
        <label>Password<input type="password" required autoComplete="current-password" value={f.password} onChange={(e) => setF({ ...f, password: e.target.value })} /></label>
        {err && <p className="error">{err}</p>}
        <button className="btn block" disabled={busy}>{busy ? 'Logging in...' : 'Log in'}</button>
      </form>
      <p className="muted">New student? <Link to="/register">Create an account</Link></p>
    </AuthShell>
  )
}
