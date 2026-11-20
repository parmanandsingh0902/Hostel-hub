import { useEffect, useState } from 'react'
import { api, CATEGORIES } from '../api'
import { useAuth } from '../AuthContext'
import { StatusBadge, Tracker, Plate, Empty, useToast, fmt } from '../components'

export default function StudentDashboard() {
  const { user } = useAuth()
  const toast = useToast()
  const blank = { title: '', category: CATEGORIES[0], description: '', roomNumber: user.roomNumber || '' }
  const [list, setList] = useState(null)
  const [form, setForm] = useState(blank)
  const [editId, setEditId] = useState(null)
  const [err, setErr] = useState('')
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })

  const load = () => api('/api/complaints').then(setList).catch((e) => { setErr(e.message); setList([]) })
  useEffect(() => { load() }, [])

  async function submit(e) {
    e.preventDefault()
    setErr('')
    try {
      if (editId) await api(`/api/complaints/${editId}`, { method: 'PUT', body: form })
      else await api('/api/complaints', { method: 'POST', body: form })
      toast(editId ? 'Complaint updated' : 'Complaint submitted')
      setForm(blank); setEditId(null); load()
    } catch (ex) { setErr(ex.message) }
  }
  async function remove(id) {
    if (!confirm('Delete this complaint?')) return
    try { await api(`/api/complaints/${id}`, { method: 'DELETE' }); toast('Complaint deleted'); load() } catch (ex) { toast(ex.message, 'bad') }
  }
  function edit(c) {
    setEditId(c.id)
    setForm({ title: c.title, category: c.category, description: c.description, roomNumber: c.roomNumber })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }
  const open = (list || []).filter((c) => !['RESOLVED', 'CLOSED'].includes(c.status)).length

  return (
    <main className="page">
      <div className="head">
        <div><h1>Hi, {user.name.split(' ')[0]}</h1>
          <p className="muted">{list ? `${open} open · ${list.length - open} resolved` : 'Loading your complaints...'}</p></div>
        <Plate room={user.roomNumber} />
      </div>

      <div className="split">
        <form className="panel sticky" onSubmit={submit}>
          <h3>{editId ? 'Edit complaint' : 'Report an issue'}</h3>
          <label>Title<input required value={form.title} onChange={set('title')} placeholder="Fan not working" /></label>
          <div className="grid2">
            <label>Category<select value={form.category} onChange={set('category')}>{CATEGORIES.map((c) => <option key={c}>{c}</option>)}</select></label>
            <label>Room<input required value={form.roomNumber} onChange={set('roomNumber')} /></label>
          </div>
          <label>What's wrong?<textarea required rows={4} value={form.description} onChange={set('description')} placeholder="Describe the problem" /></label>
          {err && <p className="error">{err}</p>}
          <div className="row">
            <button className="btn">{editId ? 'Save changes' : 'Submit complaint'}</button>
            {editId && <button type="button" className="btn ghost" onClick={() => { setEditId(null); setForm(blank) }}>Cancel</button>}
          </div>
        </form>

        <section className="stack">
          {list === null && [1, 2].map((i) => <div key={i} className="panel skeleton" />)}
          {list?.length === 0 && <Empty title="No complaints yet" hint="Report your first issue using the form." />}
          {list?.map((c) => (
            <article className="panel ticket" key={c.id}>
              <div className="between">
                <div><h3>{c.title}</h3><p className="muted">{c.category} · Room {c.roomNumber} · {fmt(c.createdAt)}</p></div>
                <StatusBadge status={c.status} />
              </div>
              <p>{c.description}</p>
              <Tracker status={c.status} />
              <div className="between">
                <span className="muted">{c.assignedTo ? `Assigned to ${c.assignedTo}` : 'Waiting for a warden to assign'}</span>
                {c.status === 'PENDING' && (
                  <div className="row">
                    <button className="btn ghost sm" onClick={() => edit(c)}>Edit</button>
                    <button className="btn danger sm" onClick={() => remove(c.id)}>Delete</button>
                  </div>
                )}
              </div>
            </article>
          ))}
        </section>
      </div>
    </main>
  )
}
