import React, { createContext, useContext, useEffect, useRef, useState, useCallback } from 'react'
import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import { useAuth } from './AuthContext'

const WebSocketContext = createContext(null)

// Helper to resolve the correct WebSocket / SockJS URL with robust normalization
export function buildWsUrl(wsUrl, apiUrl) {
  const rawBase = (wsUrl || apiUrl || '').trim()
  if (!rawBase) {
    return '/ws'
  }
  const cleanBase = rawBase.replace(/\/+$/, '')
  if (cleanBase.endsWith('/ws')) {
    return cleanBase
  }
  return `${cleanBase}/ws`
}

export const useWebSocket = () => {
  const context = useContext(WebSocketContext)
  if (!context) {
    throw new Error('useWebSocket must be used within a WebSocketProvider')
  }
  return context
}

export function WebSocketProvider({ children }) {
  const { user } = useAuth()
  const [status, setStatus] = useState('disconnected') // 'disconnected' | 'connecting' | 'connected' | 'reconnecting'
  const clientRef = useRef(null)
  const subscriptionsRef = useRef(new Map()) // destination -> Set of handler callbacks
  const activeStompSubsRef = useRef(new Map()) // destination -> StompSubscription object

  // Helper to resolve the correct WebSocket / SockJS URL
  const getWsUrl = () => {
    const wsEnv = typeof import.meta !== 'undefined' ? import.meta.env?.VITE_WS_URL : undefined
    const apiEnv = typeof import.meta !== 'undefined' ? import.meta.env?.VITE_API_URL : undefined
    return buildWsUrl(wsEnv, apiEnv)
  }

  // Resubscribe to all active topics upon connection or reconnection
  const resubscribeAll = useCallback(() => {
    const client = clientRef.current
    if (!client || !client.connected) return

    // Clear existing raw stomp subscriptions before rebinding
    activeStompSubsRef.current.forEach((sub) => {
      try {
        sub.unsubscribe()
      } catch (e) {
        // Ignore cleanup errors on stale handles
      }
    })
    activeStompSubsRef.current.clear()

    // Bind every registered destination
    subscriptionsRef.current.forEach((handlers, destination) => {
      if (handlers.size > 0) {
        try {
          const stompSub = client.subscribe(destination, (message) => {
            let parsed = null
            try {
              parsed = JSON.parse(message.body)
            } catch {
              parsed = message.body
            }
            handlers.forEach((handler) => {
              try {
                handler(parsed)
              } catch (err) {
                console.error(`Error in STOMP message handler for ${destination}:`, err)
              }
            })
          })
          activeStompSubsRef.current.set(destination, stompSub)
        } catch (e) {
          console.error(`Failed to subscribe to ${destination}:`, e)
        }
      }
    })
  }, [])

  // Subscribe to a STOMP destination
  const subscribe = useCallback((destination, handler) => {
    if (!destination || typeof handler !== 'function') {
      return () => {}
    }

    // Register handler in memory
    if (!subscriptionsRef.current.has(destination)) {
      subscriptionsRef.current.set(destination, new Set())
    }
    subscriptionsRef.current.get(destination).add(handler)

    const client = clientRef.current
    // If client is already connected and this is the first handler for this destination, subscribe on the broker
    if (client && client.connected && !activeStompSubsRef.current.has(destination)) {
      try {
        const stompSub = client.subscribe(destination, (message) => {
          let parsed = null
          try {
            parsed = JSON.parse(message.body)
          } catch {
            parsed = message.body
          }
          const currentHandlers = subscriptionsRef.current.get(destination)
          if (currentHandlers) {
            currentHandlers.forEach((h) => {
              try {
                h(parsed)
              } catch (err) {
                console.error(`Error in STOMP handler for ${destination}:`, err)
              }
            })
          }
        })
        activeStompSubsRef.current.set(destination, stompSub)
      } catch (e) {
        console.error(`STOMP subscribe error for ${destination}:`, e)
      }
    }

    // Return cleanup function
    return () => {
      const handlers = subscriptionsRef.current.get(destination)
      if (handlers) {
        handlers.delete(handler)
        if (handlers.size === 0) {
          subscriptionsRef.current.delete(destination)
          const activeSub = activeStompSubsRef.current.get(destination)
          if (activeSub) {
            try {
              activeSub.unsubscribe()
            } catch (e) {
              // Ignore unsubscribe errors
            }
            activeStompSubsRef.current.delete(destination)
          }
        }
      }
    }
  }, [])

  // Send a message over STOMP
  const send = useCallback((destination, payload) => {
    const client = clientRef.current
    if (!client || !client.connected) {
      return false
    }

    try {
      client.publish({
        destination,
        body: payload ? (typeof payload === 'string' ? payload : JSON.stringify(payload)) : ''
      })
      return true
    } catch (e) {
      console.error(`STOMP publish error to ${destination}:`, e)
      return false
    }
  }, [])

  // Establish connection when user is authenticated
  useEffect(() => {
    const token = localStorage.getItem('hh_token')

    if (!user || !token) {
      // Disconnect if user logged out
      if (clientRef.current) {
        clientRef.current.deactivate()
        clientRef.current = null
      }
      setStatus('disconnected')
      return
    }

    setStatus('connecting')

    const client = new Client({
      webSocketFactory: () => new SockJS(getWsUrl()),
      connectHeaders: {
        Authorization: `Bearer ${token}`
      },
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      debug: () => {}, // Zero logging of JWT tokens or message data
      onConnect: () => {
        setStatus('connected')
        resubscribeAll()
      },
      onDisconnect: () => {
        setStatus('disconnected')
      },
      onStompError: (frame) => {
        const errorMsg = frame.headers?.message || ''
        // Stop retrying if authentication failed
        if (
          errorMsg.toLowerCase().includes('badcredentials') ||
          errorMsg.toLowerCase().includes('expired') ||
          errorMsg.toLowerCase().includes('unauthorized')
        ) {
          client.deactivate()
          setStatus('disconnected')
        } else {
          setStatus('reconnecting')
        }
      },
      onWebSocketClose: (event) => {
        // If closed abnormally, set status to reconnecting (unless cleanly deactivated)
        setStatus((prev) => (prev === 'connected' ? 'reconnecting' : prev))
      }
    })

    clientRef.current = client
    client.activate()

    return () => {
      if (clientRef.current) {
        clientRef.current.deactivate()
        clientRef.current = null
      }
      setStatus('disconnected')
    }
  }, [user, resubscribeAll])

  return (
    <WebSocketContext.Provider value={{ status, subscribe, send, client: clientRef.current }}>
      {children}
    </WebSocketContext.Provider>
  )
}
