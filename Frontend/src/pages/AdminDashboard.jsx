import { useEffect, useState } from 'react'
import { api, STATUSES, CATEGORIES, label } from '../api'
import { StatusBadge, Plate, Empty, useToast, fmt } from '../components'

export default function AdminDashboard() {
  const toast = useToast()
  const [list, setList] = useState(null)
  const [cat, setCat] = useState('')
  const [st, setSt] = useState('')
  const [q, setQ] = useState('')
  const [assignees, setAssignees] = useState({})
  const [err, setErr] = useState('')

  const load = () => api('/api/complaints').then(setList).catch((e) => { setErr(e.message); setList([]) })
  useEffect(() => { load() }, [])

  const all = list || []
  const count = (...s) => all.filter((c) => s.includes(c.status)).length
  const pending = count('PENDING'), active = count('ASSIGNED', 'IN_PROGRESS'), done = count('RESOLVED', 'CLOSED')
  const term = q.trim().toLowerCase()
  const shown = all.filter((c) => (!cat || c.category === cat) && (!st || c.status === st) &&
    (!term || [c.title, c.description, c.studentName, c.roomNumber].some((v) => (v || '').toLowerCase().includes(term))))

  async function act(path, body, msg) {
    setErr('')
    try { await api(path, { method: 'PUT', body }); toast(msg); load() } catch (ex) { setErr(ex.message) }
  }
  const pct = (n) => `${all.length ? (n / all.length) * 100 : 0}%`

  return (
    <main className="page wide">
      <div className="head"><div><h1>Complaint board</h1><p className="muted">Everything students have reported, in one place.</p></div></div>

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
          <input type="search" placeholder="Search title, student or room" value={q} onChange={(e) => setQ(e.target.value)} />
          <select value={cat} onChange={(e) => setCat(e.target.value)}>
            <option value="">All categories</option>{CATEGORIES.map((c) => <option key={c}>{c}</option>)}
          </select>
          <select value={st} onChange={(e) => setSt(e.target.value)}>
            <option value="">All statuses</option>{STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
          </select>
          {(cat || st || q) && <button className="btn ghost sm" onClick={() => { setCat(''); setSt(''); setQ('') }}>Clear filters</button>}
        </div>
        {err && <p className="error">{err}</p>}
        <div className="scroll">
          <table>
            <thead><tr><th>Room</th><th>Complaint</th><th>Student</th><th>Date</th><th>Status</th><th>Assign to</th><th>Move to</th></tr></thead>
            <tbody>
              {list === null && <tr><td colSpan={7}><div className="skeleton line" /></td></tr>}
              {list && shown.length === 0 && <tr><td colSpan={7}><Empty title="Nothing here" hint="No complaints match these filters." /></td></tr>}
              {shown.map((c) => (
                <tr key={c.id}>
                  <td><Plate room={c.roomNumber} /></td>
                  <td className="w"><b>{c.title}</b><span className="tag">{c.category}</span><br /><small className="muted">{c.description}</small></td>
                  <td>{c.studentName || c.studentId}</td>
                  <td className="nw">{fmt(c.createdAt)}</td>
                  <td><StatusBadge status={c.status} /></td>
                  <td>
                    <div className="row nowrap">
                      <input className="mini" placeholder="Staff name" value={assignees[c.id] ?? c.assignedTo ?? ''}
                        onChange={(e) => setAssignees({ ...assignees, [c.id]: e.target.value })} />
                      <button className="btn sm" disabled={!(assignees[c.id] || '').trim()}
                        onClick={() => act(`/api/admin/complaints/${c.id}/assign`, { assignedTo: assignees[c.id].trim() }, 'Complaint assigned')}>Assign</button>
                    </div>
                  </td>
                  <td>
                    <select value={c.status} onChange={(e) => act(`/api/admin/complaints/${c.id}/status`, { status: e.target.value }, `Moved to ${label(e.target.value)}`)}>
                      {STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
                    </select>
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
