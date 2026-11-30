import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api, ANNOUNCEMENT_PRIORITIES, priorityLabel } from '../api'
import { useAuth } from '../AuthContext'
import { useWebSocket } from '../WebSocketContext'
import { PriorityBadge, Empty, useToast, fmt } from '../components'

export default function Announcements() {
  const { user } = useAuth()
  const toast = useToast()
  const { status: wsStatus, subscribe } = useWebSocket()
  const [searchParams, setSearchParams] = useSearchParams()

  const [groups, setGroups] = useState(null)
  const [myGroupIds, setMyGroupIds] = useState(new Set())
  const [selectedGroupId, setSelectedGroupId] = useState(null)
  const [announcements, setAnnouncements] = useState(null)

  // Creation form
  const [form, setForm] = useState({ title: '', priority: 'NORMAL', content: '' })
  const [busy, setBusy] = useState(false)
  const [actionId, setActionId] = useState(null)
  const [err, setErr] = useState('')

  const isStaff = user?.role === 'WARDEN' || user?.role === 'ADMIN'
  const prevStatusRef = useRef(wsStatus)

  // Load groups accessible to this user
  useEffect(() => {
    async function loadGroups() {
      try {
        if (user?.role === 'STUDENT') {
          // Students only have access to announcements for their own groups
          const myGroups = await api('/api/users/me/groups')
          setGroups(myGroups || [])
          setMyGroupIds(new Set((myGroups || []).map((g) => g.id)))
          const initialId = searchParams.get('groupId')
            ? Number(searchParams.get('groupId'))
            : (myGroups && myGroups.length > 0 ? myGroups[0].id : null)
          setSelectedGroupId(initialId)
        } else {
          // Wardens and Admins can browse all groups
          const [allGroups, myGroups] = await Promise.all([
            api('/api/groups'),
            api('/api/users/me/groups').catch(() => [])
          ])
          setGroups(allGroups || [])
          setMyGroupIds(new Set((myGroups || []).map((g) => g.id)))
          const initialId = searchParams.get('groupId')
            ? Number(searchParams.get('groupId'))
            : (allGroups && allGroups.length > 0 ? allGroups[0].id : null)
          setSelectedGroupId(initialId)
        }
      } catch (e) {
        setErr(e.message)
        setGroups([])
      }
    }
    loadGroups()
  }, [user])

  // Load announcements whenever selectedGroupId changes
  const loadAnnouncements = async (groupId) => {
    if (!groupId) {
      setAnnouncements([])
      return
    }
    setAnnouncements(null)
    setErr('')
    try {
      const data = await api(`/api/groups/${groupId}/announcements`)
      setAnnouncements(data || [])
    } catch (e) {
      setErr(e.message)
      setAnnouncements([])
    }
  }

  useEffect(() => {
    if (selectedGroupId) {
      loadAnnouncements(selectedGroupId)
      setSearchParams({ groupId: selectedGroupId }, { replace: true })
    }
  }, [selectedGroupId])

  // Real-time announcement subscription for selected group
  useEffect(() => {
    if (!selectedGroupId || !subscribe) return

    const destination = `/topic/groups/${selectedGroupId}/announcements`
    const unsubscribe = subscribe(destination, (newAnnouncement) => {
      if (!newAnnouncement || !newAnnouncement.id) return
      // Ensure incoming announcement matches current selected group
      if (newAnnouncement.groupId && Number(newAnnouncement.groupId) !== Number(selectedGroupId)) return

      setAnnouncements((prev) => {
        if (!prev) return [newAnnouncement]
        if (prev.some((a) => a.id === newAnnouncement.id)) return prev
        return [newAnnouncement, ...prev]
      })
      toast(`New announcement: ${newAnnouncement.title}`)
    })

    return () => {
      if (unsubscribe) unsubscribe()
    }
  }, [selectedGroupId, subscribe])

  // Reconnection recovery: reload announcements if reconnecting to catch missed notices
  useEffect(() => {
    if (prevStatusRef.current !== 'connected' && wsStatus === 'connected' && selectedGroupId) {
      loadAnnouncements(selectedGroupId)
    }
    prevStatusRef.current = wsStatus
  }, [wsStatus, selectedGroupId])

  // Handle publishing announcement
  async function handleSubmit(e) {
    e.preventDefault()
    if (!selectedGroupId) return
    setErr('')
    setBusy(true)
    try {
      await api(`/api/groups/${selectedGroupId}/announcements`, {
        method: 'POST',
        body: {
          title: form.title.trim(),
          priority: form.priority,
          content: form.content.trim()
        }
      })
      toast('Announcement published')
      setForm({ title: '', priority: 'NORMAL', content: '' })
      loadAnnouncements(selectedGroupId)
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setBusy(false)
    }
  }

  // Handle deleting announcement
  async function handleDelete(announcementId) {
    if (!confirm('Are you sure you want to delete this announcement?')) return
    setErr('')
    setActionId(announcementId)
    try {
      await api(`/api/announcements/${announcementId}`, { method: 'DELETE' })
      toast('Announcement deleted')
      loadAnnouncements(selectedGroupId)
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setActionId(null)
    }
  }

  // Check if current user can publish to the selected group
  const canPublish =
    user?.role === 'ADMIN' ||
    (user?.role === 'WARDEN' && selectedGroupId && myGroupIds.has(selectedGroupId))

  const selectedGroup = (groups || []).find((g) => g.id === selectedGroupId)

  const renderConnectionBadge = () => {
    switch (wsStatus) {
      case 'connected':
        return <span className="badge" style={{ background: '#E8F8F0', color: 'var(--green)', fontSize: 11 }}><i />Live</span>
      case 'connecting':
        return <span className="badge" style={{ background: '#FFF1D6', color: 'var(--warn)', fontSize: 11 }}><i />Connecting...</span>
      case 'reconnecting':
        return <span className="badge" style={{ background: '#FFF1D6', color: 'var(--warn)', fontSize: 11 }}><i />Reconnecting...</span>
      default:
        return <span className="badge" style={{ background: '#EAEBFA', color: 'var(--mut)', fontSize: 11 }}><i />Offline</span>
    }
  }

  return (
    <main className="page">
      <div className="head">
        <div>
          <div className="row" style={{ gap: 10, alignItems: 'center' }}>
            <h1 style={{ margin: 0 }}>Hostel Announcements</h1>
            {renderConnectionBadge()}
          </div>
          <p className="muted" style={{ marginTop: 4 }}>Official updates, maintenance notices, and hostel alerts.</p>
        </div>
      </div>

      {/* Group Selector Bar */}
      <section className="panel" style={{ marginBottom: 20 }}>
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <div className="row">
            <span style={{ fontWeight: 700, fontSize: 14 }}>Hostel Group:</span>
            <select
              style={{ width: 'auto', minWidth: 220 }}
              value={selectedGroupId || ''}
              onChange={(e) => setSelectedGroupId(Number(e.target.value))}
            >
              {groups === null && <option value="">Loading groups...</option>}
              {groups && groups.length === 0 && <option value="">No groups available</option>}
              {groups?.map((g) => (
                <option key={g.id} value={g.id}>
                  {g.name} ({g.sectionCode}) {myGroupIds.has(g.id) ? '· Joined' : ''}
                </option>
              ))}
            </select>
          </div>
          {selectedGroup && (
            <span className="plate" style={{ fontSize: 13, padding: '4px 10px' }}>
              {selectedGroup.sectionCode}
            </span>
          )}
        </div>
      </section>

      {err && <p className="error" style={{ marginBottom: 16 }}>{err}</p>}

      <div className="split">
        {/* Left Column: Post Announcement (Staff only) */}
        {isStaff && (
          <div className="stack">
            <form className="panel sticky" onSubmit={handleSubmit}>
              <h3>Publish announcement</h3>
              {!canPublish && user?.role === 'WARDEN' && (
                <p className="muted" style={{ fontSize: 13, color: 'var(--warn)', marginBottom: 12 }}>
                  Note: Wardens can only publish to groups they are assigned to. You are not a member of this group.
                </p>
              )}
              <label>
                Title
                <input
                  required
                  maxLength={255}
                  placeholder="e.g. Water Maintenance Notice"
                  value={form.title}
                  disabled={!canPublish || busy}
                  onChange={(e) => setForm({ ...form, title: e.target.value })}
                />
              </label>
              <label>
                Priority
                <select
                  value={form.priority}
                  disabled={!canPublish || busy}
                  onChange={(e) => setForm({ ...form, priority: e.target.value })}
                >
                  {ANNOUNCEMENT_PRIORITIES.map((p) => (
                    <option key={p} value={p}>{priorityLabel(p)}</option>
                  ))}
                </select>
              </label>
              <label>
                Content
                <textarea
                  required
                  rows={4}
                  maxLength={3000}
                  placeholder="Write announcement details..."
                  value={form.content}
                  disabled={!canPublish || busy}
                  onChange={(e) => setForm({ ...form, content: e.target.value })}
                />
              </label>
              <button className="btn block" disabled={!canPublish || busy}>
                {busy ? 'Publishing...' : 'Publish announcement'}
              </button>
            </form>
          </div>
        )}

        {/* Right Column (or Full Width if Student): Announcements Feed */}
        <section className="stack" style={{ gridColumn: isStaff ? undefined : '1 / -1' }}>
          {announcements === null && [1, 2].map((i) => <div key={i} className="panel skeleton" />)}
          {announcements && announcements.length === 0 && (
            <Empty
              title="No announcements yet"
              hint={selectedGroupId ? "No announcements have been published for this group." : "Please select a group."}
            />
          )}
          {announcements?.map((a) => {
            const canDelete =
              user?.role === 'ADMIN' ||
              (user?.role === 'WARDEN' && a.authorId === user?.id)

            return (
              <article className="panel" key={a.id} style={{ position: 'relative' }}>
                <div className="between">
                  <div>
                    <h3 style={{ margin: '0 0 6px' }}>{a.title}</h3>
                    <p className="muted" style={{ fontSize: 13 }}>
                      Posted by <b>{a.authorName}</b> ({a.authorRole}) · {fmt(a.createdAt)}
                    </p>
                  </div>
                  <PriorityBadge priority={a.priority} />
                </div>
                <p style={{ marginTop: 12, whiteSpace: 'pre-line', fontSize: 15, lineHeight: 1.6 }}>
                  {a.content}
                </p>
                {canDelete && (
                  <div className="row" style={{ marginTop: 16, justifyContent: 'flex-end' }}>
                    <button
                      className="btn danger sm"
                      disabled={actionId === a.id}
                      onClick={() => handleDelete(a.id)}
                    >
                      {actionId === a.id ? 'Deleting...' : 'Delete'}
                    </button>
                  </div>
                )}
              </article>
            )
          })}
        </section>
      </div>
    </main>
  )
}
