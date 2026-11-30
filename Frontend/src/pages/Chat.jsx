import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { api } from '../api'
import { useAuth } from '../AuthContext'
import { useWebSocket } from '../WebSocketContext'
import { Empty, useToast, fmt } from '../components'

export default function Chat() {
  const { user } = useAuth()
  const toast = useToast()
  const { status: wsStatus, subscribe, send } = useWebSocket()
  const [searchParams, setSearchParams] = useSearchParams()

  const [conversations, setConversations] = useState(null)
  const [selectedConvId, setSelectedConvId] = useState(null)
  const [activeConvDetails, setActiveConvDetails] = useState(null)
  const [messages, setMessages] = useState(null)
  const [messageText, setMessageText] = useState('')
  const [sending, setSending] = useState(false)
  const [err, setErr] = useState('')

  // New conversation panels
  const [showNewDirect, setShowNewDirect] = useState(false)
  const [directRecipientId, setDirectRecipientId] = useState('')
  const [directBusy, setDirectBusy] = useState(false)

  const [showNewGroup, setShowNewGroup] = useState(false)
  const [userGroups, setUserGroups] = useState([])
  const [selectedGroupId, setSelectedGroupId] = useState('')
  const [groupBusy, setGroupBusy] = useState(false)

  // Show participants panel
  const [showParticipants, setShowParticipants] = useState(false)

  const messagesEndRef = useRef(null)
  const prevStatusRef = useRef(wsStatus)

  // Scroll to bottom of message thread
  const scrollToBottom = () => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }

  // Load all user conversations
  const loadConversations = async (autoSelectId = null) => {
    try {
      const data = await api('/api/conversations')
      setConversations(data || [])

      if (autoSelectId) {
        setSelectedConvId(autoSelectId)
      } else if (!selectedConvId && data && data.length > 0) {
        const queryId = searchParams.get('id') ? Number(searchParams.get('id')) : null
        if (queryId && data.some((c) => c.id === queryId)) {
          setSelectedConvId(queryId)
        } else {
          setSelectedConvId(data[0].id)
        }
      }
    } catch (e) {
      setErr(e.message)
      setConversations([])
    }
  }

  // Load user's groups for group conversation creator
  const loadUserGroups = async () => {
    try {
      const groupsData = user?.role === 'ADMIN'
        ? await api('/api/groups')
        : await api('/api/users/me/groups')
      setUserGroups(groupsData || [])
      if (groupsData && groupsData.length > 0) {
        setSelectedGroupId(groupsData[0].id)
      }
    } catch (e) {
      setUserGroups([])
    }
  }

  // Load messages and details for selected conversation (REST fallback & initial load)
  const loadMessages = async (convId) => {
    if (!convId) return
    setMessages(null)
    setErr('')
    try {
      const [msgs, details] = await Promise.all([
        api(`/api/conversations/${convId}/messages`),
        api(`/api/conversations/${convId}`).catch(() => null)
      ])
      setMessages(msgs || [])
      setActiveConvDetails(details)

      // Mark conversation as read via REST and STOMP
      api(`/api/conversations/${convId}/read`, { method: 'PATCH' }).catch(() => {})
      send(`/app/chat/${convId}/read`, {})

      // Clear unread count locally
      setConversations((prev) =>
        (prev || []).map((c) => (c.id === convId ? { ...c, unreadCount: 0 } : c))
      )
    } catch (e) {
      setErr(e.message)
      setMessages([])
    }
  }

  useEffect(() => {
    loadConversations()
    loadUserGroups()
  }, [])

  useEffect(() => {
    if (selectedConvId) {
      loadMessages(selectedConvId)
      setSearchParams({ id: selectedConvId }, { replace: true })
    }
  }, [selectedConvId])

  useEffect(() => {
    scrollToBottom()
  }, [messages])

  // Handle reconnect: recover missed messages through REST
  useEffect(() => {
    if (prevStatusRef.current === 'reconnecting' && wsStatus === 'connected') {
      if (selectedConvId) {
        loadMessages(selectedConvId)
      }
      loadConversations()
    }
    prevStatusRef.current = wsStatus
  }, [wsStatus, selectedConvId])

  // Real-time STOMP subscription for the currently open conversation
  useEffect(() => {
    if (!selectedConvId) return

    // 1. Subscribe to incoming messages
    const unsubscribeMessages = subscribe(`/topic/conversations/${selectedConvId}`, (incomingMsg) => {
      if (!incomingMsg || !incomingMsg.id) return

      setMessages((prev) => {
        if (!prev) return [incomingMsg]
        // Deduplicate against messages already in state
        if (prev.some((m) => m.id === incomingMsg.id)) return prev
        const updated = [...prev, incomingMsg]
        return updated.sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt))
      })

      // Update sidebar preview without incrementing unread (it's actively open)
      setConversations((prev) =>
        (prev || []).map((c) =>
          c.id === selectedConvId
            ? { ...c, lastMessageContent: incomingMsg.content, lastMessageTime: incomingMsg.createdAt, unreadCount: 0 }
            : c
        )
      )

      // If sent by someone else, acknowledge read status
      if (incomingMsg.senderId !== user?.id) {
        send(`/app/chat/${selectedConvId}/read`, {})
        api(`/api/conversations/${selectedConvId}/read`, { method: 'PATCH' }).catch(() => {})
      }
    })

    // 2. Subscribe to read receipts
    const unsubscribeRead = subscribe(`/topic/conversations/${selectedConvId}/read`, (readReceipt) => {
      if (!readReceipt || readReceipt.conversationId !== selectedConvId) return
      if (readReceipt.readerId === user?.id) return

      const readTime = new Date(readReceipt.readAt).getTime()
      setMessages((prev) =>
        (prev || []).map((m) => {
          if (!m.isRead && new Date(m.createdAt).getTime() <= readTime) {
            return { ...m, isRead: true }
          }
          return m
        })
      )
    })

    return () => {
      unsubscribeMessages()
      unsubscribeRead()
    }
  }, [selectedConvId, subscribe, send, user])

  // Background real-time subscription for unread count updates on other conversations
  useEffect(() => {
    if (!conversations || conversations.length === 0) return

    const unsubs = conversations.map((conv) => {
      return subscribe(`/topic/conversations/${conv.id}`, (incomingMsg) => {
        if (!incomingMsg || incomingMsg.conversationId === selectedConvId) {
          return // Active conversation is handled by the dedicated open subscriber
        }

        setConversations((prev) =>
          (prev || []).map((c) => {
            if (c.id === incomingMsg.conversationId) {
              return {
                ...c,
                lastMessageContent: incomingMsg.content,
                lastMessageTime: incomingMsg.createdAt,
                unreadCount: (c.unreadCount || 0) + 1
              }
            }
            return c
          })
        )
      })
    })

    return () => {
      unsubs.forEach((unsub) => unsub())
    }
  }, [conversations, selectedConvId, subscribe])

  // Send message via REST with immediate state update and STOMP broadcast handling
  async function handleSendMessage(e) {
    e.preventDefault()
    const content = messageText.trim()
    if (!content || !selectedConvId || sending) return

    setSending(true)
    setErr('')
    try {
      const sentMsg = await api(`/api/conversations/${selectedConvId}/messages`, {
        method: 'POST',
        body: { content }
      })
      setMessageText('')
      setMessages((prev) => {
        if (!prev) return [sentMsg]
        if (prev.some((m) => m.id === sentMsg.id)) return prev
        return [...prev, sentMsg].sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt))
      })

      // Update last message in sidebar list
      setConversations((prev) =>
        (prev || []).map((c) =>
          c.id === selectedConvId
            ? { ...c, lastMessageContent: content, lastMessageTime: sentMsg.createdAt }
            : c
        )
      )
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setSending(false)
    }
  }

  // Start new private conversation
  async function handleCreateDirect(e) {
    e.preventDefault()
    const recipientId = Number(directRecipientId)
    if (!recipientId || isNaN(recipientId) || recipientId <= 0) {
      toast('Please enter a valid numeric User ID', 'bad')
      return
    }
    if (recipientId === user?.id) {
      toast('You cannot start a conversation with yourself', 'bad')
      return
    }

    setDirectBusy(true)
    setErr('')
    try {
      const conv = await api('/api/conversations/private', {
        method: 'POST',
        body: { recipientId }
      })
      toast('Conversation opened')
      setShowNewDirect(false)
      setDirectRecipientId('')
      await loadConversations(conv.id)
    } catch (ex) {
      const friendly = ex.message?.includes('Recipient user not found')
        ? `No user found with ID #${recipientId}.`
        : ex.message
      setErr(friendly)
      toast(friendly, 'bad')
    } finally {
      setDirectBusy(false)
    }
  }

  // Open/create group conversation
  async function handleCreateGroup(e) {
    e.preventDefault()
    const gid = Number(selectedGroupId)
    if (!gid) {
      toast('Please select a hostel group', 'bad')
      return
    }

    setGroupBusy(true)
    setErr('')
    try {
      const conv = await api(`/api/conversations/group/${gid}`, { method: 'POST' })
      toast('Group conversation opened')
      setShowNewGroup(false)
      await loadConversations(conv.id)
    } catch (ex) {
      setErr(ex.message)
      toast(ex.message, 'bad')
    } finally {
      setGroupBusy(false)
    }
  }

  const activeSummary = (conversations || []).find((c) => c.id === selectedConvId)

  const renderConnectionBadge = () => {
    switch (wsStatus) {
      case 'connected':
        return <span className="badge" style={{ background: '#DDF4EA', color: 'var(--ok)', fontSize: 11 }}><i />Live</span>
      case 'connecting':
        return <span className="badge" style={{ background: '#FFF1D6', color: 'var(--warn)', fontSize: 11 }}><i />Connecting...</span>
      case 'reconnecting':
        return <span className="badge" style={{ background: '#FFF1D6', color: 'var(--warn)', fontSize: 11 }}><i />Reconnecting...</span>
      default:
        return <span className="badge" style={{ background: '#EAEBFA', color: 'var(--mut)', fontSize: 11 }}><i />Offline</span>
    }
  }

  return (
    <main className="page wide">
      <div className="head">
        <div>
          <div className="row" style={{ gap: 10, alignItems: 'center' }}>
            <h1 style={{ margin: 0 }}>Messages & Chat</h1>
            {renderConnectionBadge()}
          </div>
          <p className="muted" style={{ marginTop: 4 }}>Direct conversations and real-time group discussions.</p>
        </div>
        <div className="row">
          <button
            className={`btn sm ${showNewDirect ? 'ghost' : ''}`}
            onClick={() => {
              setShowNewDirect(!showNewDirect)
              setShowNewGroup(false)
            }}
          >
            {showNewDirect ? 'Cancel' : '+ Direct Message'}
          </button>
          <button
            className={`btn sm ${showNewGroup ? 'ghost' : ''}`}
            onClick={() => {
              setShowNewGroup(!showNewGroup)
              setShowNewDirect(false)
            }}
          >
            {showNewGroup ? 'Cancel' : '+ Group Chat'}
          </button>
        </div>
      </div>

      {err && <p className="error" style={{ marginBottom: 16 }}>{err}</p>}

      {/* New Direct Message Panel */}
      {showNewDirect && (
        <form className="panel" onSubmit={handleCreateDirect} style={{ marginBottom: 20 }}>
          <h3 style={{ margin: '0 0 8px' }}>Start a direct conversation</h3>
          <p className="muted" style={{ fontSize: 13, marginBottom: 12 }}>
            Enter the User ID of the student or warden you wish to message.
          </p>
          <div className="row nowrap">
            <input
              type="number"
              min="1"
              required
              placeholder="Recipient User ID #"
              value={directRecipientId}
              onChange={(e) => setDirectRecipientId(e.target.value)}
              style={{ maxWidth: 260 }}
            />
            <button className="btn sm" disabled={directBusy || !directRecipientId}>
              {directBusy ? 'Starting...' : 'Start Chat'}
            </button>
          </div>
        </form>
      )}

      {/* New Group Chat Panel */}
      {showNewGroup && (
        <form className="panel" onSubmit={handleCreateGroup} style={{ marginBottom: 20 }}>
          <h3 style={{ margin: '0 0 8px' }}>Open group chat</h3>
          <p className="muted" style={{ fontSize: 13, marginBottom: 12 }}>
            Select a hostel group to open or enter its discussion channel.
          </p>
          <div className="row nowrap">
            <select
              value={selectedGroupId}
              onChange={(e) => setSelectedGroupId(e.target.value)}
              style={{ maxWidth: 300 }}
            >
              {userGroups.length === 0 && <option value="">No groups available</option>}
              {userGroups.map((g) => (
                <option key={g.id} value={g.id}>
                  {g.name} ({g.sectionCode})
                </option>
              ))}
            </select>
            <button className="btn sm" disabled={groupBusy || !selectedGroupId}>
              {groupBusy ? 'Opening...' : 'Open Group Chat'}
            </button>
          </div>
        </form>
      )}

      <div className="split" style={{ gridTemplateColumns: 'minmax(280px, 340px) 1fr', minHeight: 600 }}>
        {/* Left Column: Conversations Sidebar */}
        <div className="stack">
          <div className="panel stack" style={{ padding: 16 }}>
            <div className="between" style={{ marginBottom: 8 }}>
              <h3 style={{ margin: 0, fontSize: 16 }}>Conversations</h3>
              <span className="muted" style={{ fontSize: 12 }}>
                {conversations ? `${conversations.length} total` : '...'}
              </span>
            </div>

            {conversations === null && [1, 2, 3].map((i) => <div key={i} className="panel skeleton" />)}

            {conversations && conversations.length === 0 && (
              <Empty
                title="No chats yet"
                hint="Start a direct message or open a group chat using the buttons above."
              />
            )}

            {conversations?.map((c) => {
              const isSelected = c.id === selectedConvId
              return (
                <div
                  key={c.id}
                  onClick={() => setSelectedConvId(c.id)}
                  style={{
                    padding: '12px 14px',
                    borderRadius: 12,
                    border: isSelected ? '2px solid var(--blue)' : '1px solid var(--line)',
                    background: isSelected ? '#F6F7FF' : '#fff',
                    cursor: 'pointer',
                    transition: 'all .15s'
                  }}
                >
                  <div className="between">
                    <b style={{ fontSize: 14 }}>{c.title}</b>
                    <span className="tag" style={{ fontSize: 10 }}>
                      {c.type === 'GROUP' ? 'Group' : 'Direct'}
                    </span>
                  </div>
                  <p
                    className="muted"
                    style={{
                      fontSize: 13,
                      margin: '4px 0',
                      whiteSpace: 'nowrap',
                      overflow: 'hidden',
                      textOverflow: 'ellipsis'
                    }}
                  >
                    {c.lastMessageContent || 'No messages yet'}
                  </p>
                  <div className="between" style={{ marginTop: 4, fontSize: 11 }}>
                    <span className="muted">{fmt(c.lastMessageTime || c.updatedAt)}</span>
                    {c.unreadCount > 0 && (
                      <span
                        className="badge"
                        style={{ background: 'var(--blue)', color: '#fff', padding: '2px 8px', fontSize: 11 }}
                      >
                        {c.unreadCount} new
                      </span>
                    )}
                  </div>
                </div>
              )
            })}
          </div>
        </div>

        {/* Right Column: Active Conversation Thread */}
        <section className="panel stack" style={{ display: 'flex', flexDirection: 'column', height: '100%', padding: 0 }}>
          {selectedConvId ? (
            <div style={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
              {/* Conversation Top Header */}
              <div
                style={{
                  padding: '16px 20px',
                  borderBottom: '1px solid var(--line)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center'
                }}
              >
                <div>
                  <h3 style={{ margin: '0 0 2px', fontSize: 18 }}>
                    {activeConvDetails?.title || activeSummary?.title || `Conversation #${selectedConvId}`}
                  </h3>
                  <div className="row" style={{ gap: 8, fontSize: 12 }}>
                    <span className="tag">{activeConvDetails?.type || activeSummary?.type}</span>
                    {activeConvDetails?.hostelGroupName && (
                      <span className="muted">Hostel: {activeConvDetails.hostelGroupName}</span>
                    )}
                  </div>
                </div>

                {activeConvDetails?.participants && (
                  <button
                    className="btn ghost sm"
                    onClick={() => setShowParticipants(!showParticipants)}
                  >
                    {showParticipants ? 'Hide' : `${activeConvDetails.participants.length} Participants`}
                  </button>
                )}
              </div>

              {/* Participants Drawer Panel */}
              {showParticipants && activeConvDetails?.participants && (
                <div style={{ padding: '12px 20px', background: 'var(--paper)', borderBottom: '1px solid var(--line)', fontSize: 13 }}>
                  <b style={{ display: 'block', marginBottom: 6 }}>Conversation Participants:</b>
                  <div className="row" style={{ gap: 10 }}>
                    {activeConvDetails.participants.map((p) => (
                      <span key={p.userId} className="tag" style={{ background: '#fff' }}>
                        {p.userName} ({p.userRole}) {p.userId === user?.id ? '· You' : ''}
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {/* Message Thread (Scrollable) */}
              <div
                style={{
                  flex: 1,
                  padding: '20px',
                  overflowY: 'auto',
                  maxHeight: '480px',
                  minHeight: '360px',
                  display: 'flex',
                  flexDirection: 'column',
                  gap: '12px'
                }}
              >
                {messages === null && (
                  <div className="stack">
                    {[1, 2, 3].map((i) => <div key={i} className="panel skeleton line" />)}
                  </div>
                )}

                {messages && messages.length === 0 && (
                  <Empty
                    title="No messages yet"
                    hint="Be the first to send a message in this conversation."
                  />
                )}

                {messages?.map((m) => {
                  const isMe = m.senderId === user?.id
                  return (
                    <div
                      key={m.id}
                      style={{
                        alignSelf: isMe ? 'flex-end' : 'flex-start',
                        maxWidth: '75%',
                        display: 'flex',
                        flexDirection: 'column',
                        alignItems: isMe ? 'flex-end' : 'flex-start'
                      }}
                    >
                      {!isMe && (
                        <span style={{ fontSize: 12, fontWeight: 700, color: 'var(--mut)', marginBottom: 2 }}>
                          {m.senderName}
                        </span>
                      )}
                      <div
                        style={{
                          padding: '10px 16px',
                          borderRadius: isMe ? '16px 16px 2px 16px' : '16px 16px 16px 2px',
                          background: isMe ? 'var(--blue)' : 'var(--paper)',
                          color: isMe ? '#fff' : 'var(--ink)',
                          fontSize: 14,
                          lineHeight: 1.5,
                          whiteSpace: 'pre-wrap',
                          wordBreak: 'break-word',
                          boxShadow: '0 1px 2px rgba(0,0,0,0.06)'
                        }}
                      >
                        {m.content}
                      </div>
                      <div style={{ display: 'flex', alignItems: 'center', justifyContent: isMe ? 'flex-end' : 'flex-start', marginTop: 2 }}>
                        <span style={{ fontSize: 10, color: 'var(--mut)' }}>
                          {fmt(m.createdAt)}
                        </span>
                        {isMe && (
                          m.isRead ? (
                            <span style={{ fontSize: 10, color: 'var(--blue)', marginLeft: 6, fontWeight: 700 }}>✓✓ Read</span>
                          ) : (
                            <span style={{ fontSize: 10, color: 'var(--mut)', marginLeft: 6 }}>✓ Sent</span>
                          )
                        )}
                      </div>
                    </div>
                  )
                })}
                <div ref={messagesEndRef} />
              </div>

              {/* Message Compose Input Bar */}
              <form
                onSubmit={handleSendMessage}
                style={{
                  padding: '16px 20px',
                  borderTop: '1px solid var(--line)',
                  display: 'flex',
                  gap: 12,
                  alignItems: 'center'
                }}
              >
                <input
                  type="text"
                  maxLength={2000}
                  required
                  placeholder="Type a message..."
                  value={messageText}
                  disabled={sending}
                  onChange={(e) => setMessageText(e.target.value)}
                  style={{ flex: 1, margin: 0 }}
                />
                <button
                  type="submit"
                  className="btn"
                  disabled={sending || !messageText.trim()}
                  style={{ whiteSpace: 'nowrap' }}
                >
                  {sending ? 'Sending...' : 'Send'}
                </button>
              </form>
            </div>
          ) : (
            <div style={{ padding: 40 }}>
              <Empty
                title="Select a conversation"
                hint="Choose a conversation from the left sidebar to start chatting."
              />
            </div>
          )}
        </section>
      </div>
    </main>
  )
}
