import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'
import { useAuth } from '../AuthContext'
import { Plate, Empty, fmt } from '../components'

export default function Profile() {
  const { user, logout } = useAuth()
  const [myGroups, setMyGroups] = useState(null)
  const [err, setErr] = useState('')

  const roleLabel = {
    ADMIN: 'Administrator',
    WARDEN: 'Hostel Warden',
    STUDENT: 'Student Resident'
  }[user?.role] || user?.role || 'Resident'

  useEffect(() => {
    async function loadUserGroups() {
      try {
        const groups = await api('/api/users/me/groups')
        setMyGroups(groups || [])
      } catch (e) {
        setErr(e.message)
        setMyGroups([])
      }
    }
    loadUserGroups()
  }, [])

  return (
    <main className="page">
      <div className="head">
        <div>
          <h1>My Profile & Account</h1>
          <p className="muted">Your account details and assigned hostel groups.</p>
        </div>
      </div>

      <div className="split">
        {/* Left Column: Profile Card */}
        <div className="stack">
          <div className="panel stack">
            <div className="between" style={{ alignItems: 'center' }}>
              <div className="row" style={{ gap: 12 }}>
                <span
                  style={{
                    width: 52,
                    height: 52,
                    borderRadius: '50%',
                    background: 'var(--blue)',
                    color: '#fff',
                    display: 'grid',
                    placeItems: 'center',
                    fontSize: 20,
                    fontWeight: 800
                  }}
                >
                  {user?.name?.slice(0, 2).toUpperCase()}
                </span>
                <div>
                  <h2 style={{ margin: 0, fontSize: 22 }}>{user?.name}</h2>
                  <span className="tag" style={{ margin: '4px 0 0 0', display: 'inline-block' }}>
                    {roleLabel}
                  </span>
                </div>
              </div>
            </div>

            <hr style={{ border: 'none', borderTop: '1px solid var(--line)', margin: '16px 0' }} />

            <div className="stack" style={{ gap: 12, fontSize: 14 }}>
              <div>
                <span className="muted" style={{ display: 'block', fontSize: 12, fontWeight: 700 }}>EMAIL ADDRESS</span>
                <b>{user?.email}</b>
              </div>
              <div>
                <span className="muted" style={{ display: 'block', fontSize: 12, fontWeight: 700 }}>USER ID</span>
                <code>#{user?.id}</code>
              </div>
              <div>
                <span className="muted" style={{ display: 'block', fontSize: 12, fontWeight: 700 }}>REGISTERED SINCE</span>
                <span>{fmt(user?.createdAt)}</span>
              </div>
              {user?.roomNumber && (
                <div>
                  <span className="muted" style={{ display: 'block', fontSize: 12, fontWeight: 700 }}>ROOM NUMBER</span>
                  <Plate room={user.roomNumber} />
                </div>
              )}
            </div>

            <hr style={{ border: 'none', borderTop: '1px solid var(--line)', margin: '16px 0' }} />

            {/* Read-Only Notice */}
            <div style={{ background: 'var(--paper)', padding: 12, borderRadius: 10, fontSize: 13 }}>
              <span className="muted">
                <b>Account Settings:</b> Profile details and credentials are managed through system registration and administrative services. Profile editing is not currently supported by the backend API.
              </span>
            </div>

            <button className="btn ghost danger sm" style={{ marginTop: 8 }} onClick={logout}>
              Log out of HostelHub
            </button>
          </div>
        </div>

        {/* Right Column: User's Hostel Groups */}
        <section className="stack">
          <div className="panel stack">
            <div className="between">
              <div>
                <h3>Assigned hostel groups</h3>
                <p className="muted" style={{ fontSize: 13 }}>
                  Groups determining your hostel section, wing, and announcements.
                </p>
              </div>
              <Link to="/groups" className="btn ghost sm">
                Browse all groups
              </Link>
            </div>

            {err && <p className="error">{err}</p>}

            {myGroups === null && [1, 2].map((i) => <div key={i} className="panel skeleton" />)}

            {myGroups && myGroups.length === 0 && (
              <Empty
                title="No groups assigned"
                hint="You are not currently enrolled in any hostel groups. A warden can assign you via your User ID."
              />
            )}

            {myGroups?.map((g) => (
              <div
                key={g.id}
                className="panel"
                style={{
                  background: 'var(--paper)',
                  border: '1px solid var(--line)',
                  padding: 16
                }}
              >
                <div className="between">
                  <div>
                    <h4 style={{ margin: '0 0 4px', fontSize: 16 }}>{g.name}</h4>
                    <p className="muted" style={{ margin: 0, fontSize: 13 }}>{g.description || 'No description provided'}</p>
                  </div>
                  <span className="plate" style={{ fontSize: 11, padding: '2px 8px', minWidth: 'auto' }}>
                    {g.sectionCode}
                  </span>
                </div>
                <div className="row" style={{ marginTop: 12, gap: 10 }}>
                  <Link to={`/announcements?groupId=${g.id}`} className="btn sm">
                    Group announcements
                  </Link>
                </div>
              </div>
            ))}
          </div>
        </section>
      </div>
    </main>
  )
}
