import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../AuthContext'
import { AuthShell, useToast } from '../components'

export default function Register() {
  const { register } = useAuth()
  const nav = useNavigate()
  const toast = useToast()
  const [f, setF] = useState({ name: '', email: '', password: '', roomNumber: '' })
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value })

  async function submit(e) {
    e.preventDefault()
    setErr(''); setBusy(true)
    try {
      await register(f)
      toast('Account created. Log in to continue.')
      nav('/login')
    } catch (ex) { setErr(ex.message); setBusy(false) }
  }
  return (
    <AuthShell title="Create your account" sub="Use your room number so the warden can find you.">
      <form onSubmit={submit}>
        <label>Full name<input required autoComplete="name" value={f.name} onChange={set('name')} /></label>
        <div className="grid2">
          <label>Email<input type="email" required autoComplete="email" value={f.email} onChange={set('email')} /></label>
          <label>Room number<input required value={f.roomNumber} onChange={set('roomNumber')} placeholder="e.g. B-204" /></label>
        </div>
        <label>Password<input type="password" minLength={6} required autoComplete="new-password" value={f.password} onChange={set('password')} /></label>
        {err && <p className="error">{err}</p>}
        <button className="btn block" disabled={busy}>{busy ? 'Creating...' : 'Create account'}</button>
      </form>
      <p className="muted">Already registered? <Link to="/login">Log in</Link></p>
    </AuthShell>
  )
}
