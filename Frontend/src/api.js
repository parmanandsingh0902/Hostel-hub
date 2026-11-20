// Fetch wrapper: adds the JWT, turns errors into exceptions, logs out on expired sessions.
const BASE = import.meta.env.VITE_API_URL || ''

export async function api(path, { method = 'GET', body } = {}) {
  const token = localStorage.getItem('hh_token')
  const res = await fetch(BASE + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  })
  const text = await res.text()
  let data = null
  try { data = text ? JSON.parse(text) : null } catch { data = { message: text } }
  if (res.status === 401 && token) {
    localStorage.removeItem('hh_token'); localStorage.removeItem('hh_user')
    window.location.assign('/login')
  }
  if (!res.ok) throw new Error(data?.message || `Request failed (${res.status})`)
  return data
}

export const STATUSES = ['PENDING', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED']
export const CATEGORIES = ['Electrical', 'Plumbing', 'Wi-Fi', 'Cleaning', 'Furniture', 'Other']
export const label = (s) => s.replace('_', ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase())
