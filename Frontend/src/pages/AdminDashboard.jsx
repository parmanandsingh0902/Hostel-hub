import { useEffect, useState } from 'react'
import { api, STATUSES, CATEGORIES, label, categoryLabel } from '../api'
import { useAuth } from '../AuthContext'
import { StatusBadge, Plate, Empty, useToast, fmt } from '../components'

export default function AdminDashboard() {
  const { user } = useAuth()
  const toast = useToast()
  const [list, setList] = useState(null)
  const [cat, setCat] = useState('')
  const [st, setSt] = useState('')
  const [q, setQ] = useState('')
  const [assignees, setAssignees] = useState({})
  const [customIds, setCustomIds] = useState({})
  const [actionId, setActionId] = useState(null)
  const [err, setErr] = useState('')

  const load = () => api('/api/complaints').then(setList).catch((e) => { setErr(e.message); setList([]) })
  useEffect(() => { load() }, [])

  const all = list || []
  const count = (...s) => all.filter((c) => s.includes(c.status)).length
  const pending = count('PENDING'), active = count('ASSIGNED', 'IN_PROGRESS'), done = count('RESOLVED', 'CLOSED')
  const term = q.trim().toLowerCase()
  const shown = all.filter((c) => (!cat || c.category === cat) && (!st || c.status === st) &&
    (!term || [c.title, c.description, c.studentName, c.roomNumber, c.assignedWardenName].some((v) => (v || '').toLowerCase().includes(term))))

  // Extract known wardens from complaint list plus current user if staff
  const knownWardensMap = new Map()
  if (user && (user.role === 'WARDEN' || user.role === 'ADMIN')) {
    knownWardensMap.set(user.id, { id: user.id, name: `${user.name} (You)` })
  }
  all.forEach((c) => {
    if (c.assignedWardenId && c.assignedWardenName && !knownWardensMap.has(c.assignedWardenId)) {
      knownWardensMap.set(c.assignedWardenId, { id: c.assignedWardenId, name: c.assignedWardenName })
    }
  })
  const knownWardens = Array.from(knownWardensMap.values())

  async function updateStatus(id, newStatus) {
    setErr('')
    setActionId(id)
    try {
      await api(`/api/complaints/${id}/status`, {
        method: 'PATCH',
        body: { status: newStatus }
      })
      toast(`Moved to ${label(newStatus)}`)
      load()
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setActionId(null)
    }
  }

  async function assignWarden(complaintId, rawWardenId) {
    const wardenId = Number(rawWardenId)
    if (!wardenId || isNaN(wardenId) || wardenId <= 0 || !Number.isInteger(wardenId)) {
      const msg = 'Invalid Staff ID: Please enter a positive integer.'
      setErr(msg)
      toast(msg, 'bad')
      return
    }
    setErr('')
    setActionId(complaintId)
    try {
      await api(`/api/complaints/${complaintId}/assign/${wardenId}`, { method: 'PATCH' })
      toast(`Complaint #${complaintId} assigned successfully`)
      setAssignees((prev) => { const next = { ...prev }; delete next[complaintId]; return next })
      setCustomIds((prev) => { const next = { ...prev }; delete next[complaintId]; return next })
      load()
    } catch (ex) {
      const userMsg = ex.message?.includes('Assigned user must have role')
        ? `Assignment failed: User #${wardenId} is not a registered Warden or Admin.`
        : ex.message?.includes('Warden user not found')
        ? `Assignment failed: No user found with ID #${wardenId}.`
        : `Assignment failed: ${ex.message}`
      setErr(userMsg)
      toast(userMsg, 'bad')
    } finally {
      setActionId(null)
    }
  }

  async function removeComplaint(id) {
    if (!confirm(`Are you sure you want to delete complaint #${id}?`)) return
    setErr('')
    setActionId(id)
    try {
      await api(`/api/complaints/${id}`, { method: 'DELETE' })
      toast('Complaint deleted')
      load()
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setActionId(null)
    }
  }

  const pct = (n) => `${all.length ? (n / all.length) * 100 : 0}%`

  return (
    <main className="page wide">
      <div className="head">
        <div>
          <h1>Complaint board</h1>
          <p className="muted">
            {user?.role === 'ADMIN' ? 'Administrative view (All hostel complaints)' : 'Warden view (Assigned hostel complaints)'}
          </p>
        </div>
      </div>

      <section className="panel overview">
        <div className="stats">
          <button onClick={() => setSt('')}><b>{all.length}</b>Total</button>
          <button className="s-p" onClick={() => setSt('PENDING')}><b>{pending}</b>Pending</button>
          <button className="s-a" onClick={() => setSt('IN_PROGRESS')}><b>{active}</b>Active</button>
          <button className="s-r" onClick={() => setSt('RESOLVED')}><b>{done}</b>Resolved</button>
        </div>
        <div className="split-bar" aria-hidden="true"><i className="s-p" style={{ width: pct(pending) }} /><i className="s-a" style={{ width: pct(active) }} /><i className="s-r" style={{ width: pct(done) }} /></div>
      </section>

      <section className="panel">
        <div className="row filters">
          <input type="search" placeholder="Search title, student, room or staff" value={q} onChange={(e) => setQ(e.target.value)} />
          <select value={cat} onChange={(e) => setCat(e.target.value)}>
            <option value="">All categories</option>
            {CATEGORIES.map((c) => <option key={c} value={c}>{categoryLabel(c)}</option>)}
          </select>
          <select value={st} onChange={(e) => setSt(e.target.value)}>
            <option value="">All statuses</option>
            {STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
          </select>
          {(cat || st || q) && <button className="btn ghost sm" onClick={() => { setCat(''); setSt(''); setQ('') }}>Clear filters</button>}
        </div>
        {err && <p className="error">{err}</p>}
        <div className="scroll">
          <table>
            <thead><tr><th>Room</th><th>Complaint</th><th>Student</th><th>Date</th><th>Status</th><th>Assign to</th><th>Move to</th><th>Action</th></tr></thead>
            <tbody>
              {list === null && <tr><td colSpan={8}><div className="skeleton line" /></td></tr>}
              {list && shown.length === 0 && <tr><td colSpan={8}><Empty title="Nothing here" hint="No complaints match these filters." /></td></tr>}
              {shown.map((c) => (
                <tr key={c.id}>
                  <td><Plate room={c.roomNumber} /></td>
                  <td className="w"><b>{c.title}</b><span className="tag">{categoryLabel(c.category)}</span><br /><small className="muted">{c.description}</small></td>
                  <td>{c.studentName || (c.studentEmail ? c.studentEmail.split('@')[0] : (c.studentId ? `Student #${c.studentId}` : '—'))}</td>
                  <td className="nw">{fmt(c.createdAt)}</td>
                  <td><StatusBadge status={c.status} /></td>
                  <td>
                    <div style={{ marginBottom: 4, fontSize: '13px' }}>
                      <span className="muted">Current: </span>
                      <b>{c.assignedWardenName ? `${c.assignedWardenName} (#${c.assignedWardenId})` : 'Unassigned'}</b>
                    </div>
                    <div className="row nowrap">
                      <select
                        className="mini"
                        style={{ maxWidth: '140px' }}
                        value={assignees[c.id] ?? ''}
                        onChange={(e) => setAssignees({ ...assignees, [c.id]: e.target.value })}
                      >
                        <option value="">Select staff...</option>
                        {knownWardens.map((w) => (
                          <option key={w.id} value={w.id}>
                            {w.name} (ID #{w.id})
                          </option>
                        ))}
                        <option value="manual">Manual ID (Advanced)...</option>
                      </select>
                      {assignees[c.id] === 'manual' && (
                        <input
                          className="mini"
                          type="number"
                          min="1"
                          style={{ width: '80px' }}
                          placeholder="Staff ID #"
                          value={customIds[c.id] ?? ''}
                          onChange={(e) => setCustomIds({ ...customIds, [c.id]: e.target.value })}
                          title="Manual database ID for staff not listed in known staff"
                        />
                      )}
                      {(() => {
                        const targetId = assignees[c.id] === 'manual' ? customIds[c.id] : assignees[c.id]
                        return (
                          <button
                            className="btn sm"
                            disabled={actionId === c.id || !targetId || !String(targetId).trim()}
                            onClick={() => assignWarden(c.id, targetId)}
                          >
                            {actionId === c.id ? '...' : 'Assign'}
                          </button>
                        )
                      })()}
                    </div>
                  </td>
                  <td>
                    <select
                      value={c.status}
                      disabled={actionId === c.id}
                      onChange={(e) => updateStatus(c.id, e.target.value)}
                    >
                      {STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
                    </select>
                  </td>
                  <td>
                    <button
                      className="btn danger sm"
                      disabled={actionId === c.id}
                      onClick={() => removeComplaint(c.id)}
                      title="Delete complaint"
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </main>
  )
}
