import { createContext, useContext, useState } from 'react'
import { api } from './api'

const AuthContext = createContext(null)
export const useAuth = () => useContext(AuthContext)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    try { return JSON.parse(localStorage.getItem('hh_user') || 'null') } catch { return null }
  })

  // POST /api/auth/login -> { token, user: { id, name, email, role, roomNumber } }
  async function login(email, password) {
    const data = await api('/api/auth/login', { method: 'POST', body: { email, password } })
    localStorage.setItem('hh_token', data.token)
    localStorage.setItem('hh_user', JSON.stringify(data.user))
    setUser(data.user)
    return data.user
  }
  const register = (form) => api('/api/auth/register', { method: 'POST', body: form })
  function logout() {
    localStorage.removeItem('hh_token')
    localStorage.removeItem('hh_user')
    setUser(null)
  }
  return <AuthContext.Provider value={{ user, login, register, logout }}>{children}</AuthContext.Provider>
}
