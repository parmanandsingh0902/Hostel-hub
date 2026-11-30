import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'
import { useAuth } from '../AuthContext'
import { Plate, Empty, useToast, fmt } from '../components'

export default function Groups() {
  const { user } = useAuth()
  const toast = useToast()

  const [allGroups, setAllGroups] = useState(null)
  const [myGroupIds, setMyGroupIds] = useState(new Set())
  const [selectedGroupId, setSelectedGroupId] = useState(null)
  const [members, setMembers] = useState(null)

  // Group creation form (Warden/Admin)
  const [newGroup, setNewGroup] = useState({ name: '', sectionCode: '', description: '' })
  const [createBusy, setCreateBusy] = useState(false)

  // Add member form (Warden/Admin)
  const [newMemberUserId, setNewMemberUserId] = useState('')
  const [memberActionBusy, setMemberActionBusy] = useState(false)

  const [err, setErr] = useState('')

  const isStaff = user?.role === 'WARDEN' || user?.role === 'ADMIN'

  // Load groups and user's joined groups
  const loadGroups = async () => {
    try {
      const [groupsData, myGroupsData] = await Promise.all([
        api('/api/groups'),
        api('/api/users/me/groups').catch(() => [])
      ])
      setAllGroups(groupsData || [])
      const myIds = new Set((myGroupsData || []).map((g) => g.id))
      setMyGroupIds(myIds)

      if (!selectedGroupId && groupsData && groupsData.length > 0) {
        // Default to user's first group, or first group overall
        const firstMy = groupsData.find((g) => myIds.has(g.id))
        setSelectedGroupId(firstMy ? firstMy.id : groupsData[0].id)
      }
    } catch (e) {
      setErr(e.message)
      setAllGroups([])
    }
  }

  // Load members of selected group
  const loadMembers = async (groupId) => {
    if (!groupId) return
    setMembers(null)
    try {
      const membersData = await api(`/api/groups/${groupId}/members`)
      setMembers(membersData || [])
    } catch (e) {
      setMembers([])
    }
  }

  useEffect(() => {
    loadGroups()
  }, [])

  useEffect(() => {
    if (selectedGroupId) {
      loadMembers(selectedGroupId)
    }
  }, [selectedGroupId])

  // Handle Create Group (Staff only)
  async function handleCreateGroup(e) {
    e.preventDefault()
    setErr('')
    setCreateBusy(true)
    try {
      const created = await api('/api/groups', {
        method: 'POST',
        body: {
          name: newGroup.name.trim(),
          sectionCode: newGroup.sectionCode.trim(),
          description: newGroup.description.trim()
        }
      })
      toast(`Group "${created.name}" created`)
      setNewGroup({ name: '', sectionCode: '', description: '' })
      await loadGroups()
      setSelectedGroupId(created.id)
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setCreateBusy(false)
    }
  }

  // Handle Add Member (Staff only)
  async function handleAddMember(e) {
    e.preventDefault()
    const uid = Number(newMemberUserId)
    if (!uid || isNaN(uid) || uid <= 0) {
      toast('Please enter a valid numeric User ID', 'bad')
      return
    }
    setErr('')
    setMemberActionBusy(true)
    try {
      await api(`/api/groups/${selectedGroupId}/members/${uid}`, { method: 'POST' })
      toast(`User #${uid} added to group`)
      setNewMemberUserId('')
      loadMembers(selectedGroupId)
    } catch (ex) {
      const friendly = ex.message?.includes('already a member')
        ? `User #${uid} is already a member of this group.`
        : ex.message?.includes('User not found')
        ? `No user found with ID #${uid}.`
        : ex.message
      setErr(friendly)
      toast(friendly, 'bad')
    } finally {
      setMemberActionBusy(false)
    }
  }

  // Handle Remove Member (Staff only)
  async function handleRemoveMember(userId, userName) {
    if (!confirm(`Remove ${userName || `User #${userId}`} from this group?`)) return
    setErr('')
    setMemberActionBusy(true)
    try {
      await api(`/api/groups/${selectedGroupId}/members/${userId}`, { method: 'DELETE' })
      toast('Member removed')
      loadMembers(selectedGroupId)
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setMemberActionBusy(false)
    }
  }

  // Handle Delete Group (Staff only)
  async function handleDeleteGroup(group) {
    if (!confirm(`Are you sure you want to delete group "${group.name}"? This action cannot be undone.`)) return
    setErr('')
    try {
      await api(`/api/groups/${group.id}`, { method: 'DELETE' })
      toast(`Group "${group.name}" deleted`)
      setSelectedGroupId(null)
      loadGroups()
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    }
  }

  const selectedGroup = (allGroups || []).find((g) => g.id === selectedGroupId)

  return (
    <main className="page wide">
      <div className="head">
        <div>
          <h1>Hostel Groups</h1>
          <p className="muted">Hostel blocks, wings, and sections with members and announcements.</p>
        </div>
      </div>

      {err && <p className="error" style={{ marginBottom: 16 }}>{err}</p>}

      <div className="split">
        {/* Left Column: Groups Directory & Creation */}
        <div className="stack">
          {/* Create Group Panel (Staff Only) */}
          {isStaff && (
            <form className="panel" onSubmit={handleCreateGroup}>
              <h3>Create hostel group</h3>
              <label>
                Group name
                <input
                  required
                  placeholder="e.g. Block A - First Floor"
                  value={newGroup.name}
                  onChange={(e) => setNewGroup({ ...newGroup, name: e.target.value })}
                />
              </label>
              <label>
                Section code
                <input
                  required
                  maxLength={50}
                  placeholder="e.g. BLK-A-1F"
                  value={newGroup.sectionCode}
                  onChange={(e) => setNewGroup({ ...newGroup, sectionCode: e.target.value })}
                />
              </label>
              <label>
                Description
                <textarea
                  rows={2}
                  maxLength={1000}
                  placeholder="Wing or floor details..."
                  value={newGroup.description}
                  onChange={(e) => setNewGroup({ ...newGroup, description: e.target.value })}
                />
              </label>
              <button className="btn block" disabled={createBusy}>
                {createBusy ? 'Creating...' : 'Create group'}
              </button>
            </form>
          )}

          {/* Groups Directory List */}
          <div className="panel stack">
            <h3>Groups directory</h3>
            {allGroups === null && [1, 2, 3].map((i) => <div key={i} className="panel skeleton" />)}
            {allGroups && allGroups.length === 0 && (
              <Empty title="No groups found" hint="No hostel groups have been created yet." />
            )}
            {allGroups?.map((g) => {
              const isSelected = g.id === selectedGroupId
              const isMyGroup = myGroupIds.has(g.id)
              return (
                <div
                  key={g.id}
                  onClick={() => setSelectedGroupId(g.id)}
                  style={{
                    padding: '14px',
                    borderRadius: '12px',
                    border: isSelected ? '2px solid var(--blue)' : '1px solid var(--line)',
                    background: isSelected ? '#F6F7FF' : '#fff',
                    cursor: 'pointer',
                    transition: 'all .15s'
                  }}
                >
                  <div className="between">
                    <b>{g.name}</b>
                    <span className="plate" style={{ fontSize: '11px', padding: '2px 8px', minWidth: 'auto' }}>
                      {g.sectionCode}
                    </span>
                  </div>
                  {g.description && <p className="muted" style={{ fontSize: '13px', margin: '4px 0' }}>{g.description}</p>}
                  <div className="between" style={{ marginTop: '8px', fontSize: '12px' }}>
                    <span className="muted">Group ID #{g.id}</span>
                    {isMyGroup && (
                      <span className="tag" style={{ background: '#DDF4EA', color: 'var(--ok)' }}>
                        Joined
                      </span>
                    )}
                  </div>
                </div>
              )
            })}
          </div>
        </div>

        {/* Right Column: Selected Group Detail & Member Management */}
        <section className="stack">
          {selectedGroup ? (
            <div className="panel stack">
              <div className="between">
                <div>
                  <h2>{selectedGroup.name}</h2>
                  <p className="muted">
                    Section Code: <b>{selectedGroup.sectionCode}</b> · Created {fmt(selectedGroup.createdAt)}
                  </p>
                </div>
                <div className="row">
                  <Link to={`/announcements?groupId=${selectedGroup.id}`} className="btn sm">
                    View announcements
                  </Link>
                  {isStaff && (
                    <button
                      className="btn danger sm"
                      onClick={() => handleDeleteGroup(selectedGroup)}
                    >
                      Delete group
                    </button>
                  )}
                </div>
              </div>

              {selectedGroup.description && (
                <p style={{ marginTop: 8, fontSize: '15px' }}>{selectedGroup.description}</p>
              )}

              {/* Members Section */}
              <div style={{ marginTop: 20 }}>
                <div className="between" style={{ marginBottom: 12 }}>
                  <h3>Group members ({members ? members.length : '...'})</h3>
                </div>

                {/* Add Member Form (Staff Only) */}
                {isStaff && (
                  <form onSubmit={handleAddMember} style={{ marginBottom: 16 }}>
                    <div className="row nowrap">
                      <input
                        className="mini"
                        type="number"
                        min="1"
                        required
                        placeholder="Student / Warden User ID #"
                        value={newMemberUserId}
                        onChange={(e) => setNewMemberUserId(e.target.value)}
                        style={{ flex: 1, minWidth: 200 }}
                      />
                      <button className="btn sm" disabled={memberActionBusy || !newMemberUserId}>
                        {memberActionBusy ? '...' : 'Add member'}
                      </button>
                    </div>
                  </form>
                )}

                {/* Member Table */}
                <div className="scroll">
                  <table>
                    <thead>
                      <tr>
                        <th>ID</th>
                        <th>Name</th>
                        <th>Email</th>
                        <th>Role</th>
                        <th>Joined</th>
                        {isStaff && <th>Action</th>}
                      </tr>
                    </thead>
                    <tbody>
                      {members === null && (
                        <tr><td colSpan={isStaff ? 6 : 5}><div className="skeleton line" /></td></tr>
                      )}
                      {members && members.length === 0 && (
                        <tr>
                          <td colSpan={isStaff ? 6 : 5}>
                            <Empty title="No members yet" hint="No users have been assigned to this group." />
                          </td>
                        </tr>
                      )}
                      {members?.map((m) => (
                        <tr key={m.userId}>
                          <td><b>#{m.userId}</b></td>
                          <td>{m.name}</td>
                          <td className="muted">{m.email}</td>
                          <td>
                            <span className="tag">{m.role}</span>
                          </td>
                          <td className="nw">{fmt(m.joinedAt)}</td>
                          {isStaff && (
                            <td>
                              <button
                                className="btn danger sm"
                                disabled={memberActionBusy}
                                onClick={() => handleRemoveMember(m.userId, m.name)}
                              >
                                Remove
                              </button>
                            </td>
                          )}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
          ) : (
            <div className="panel">
              <Empty title="Select a group" hint="Choose a hostel group from the left panel to view its members." />
            </div>
          )}
        </section>
      </div>
    </main>
  )
}
