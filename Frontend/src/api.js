// Fetch wrapper: adds the JWT, turns errors into exceptions, logs out on expired sessions.
const RAW_BASE = (typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_URL) || ''

export function buildApiUrl(base, path) {
  let cleanBase = (base || '').trim().replace(/\/+$/, '')
  let cleanPath = (path || '').trim()

  if (!cleanPath.startsWith('/')) {
    cleanPath = '/' + cleanPath
  }

  // Prevent duplicate /api when base URL is configured with a trailing /api
  if (cleanBase.endsWith('/api') && cleanPath.startsWith('/api/')) {
    cleanPath = cleanPath.slice(4)
  }

  return cleanBase + cleanPath
}

export async function api(path, { method = 'GET', body } = {}) {
  const token = localStorage.getItem('hh_token')
  const url = buildApiUrl(RAW_BASE, path)
  const res = await fetch(url, {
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

export const CATEGORIES = [
  'ELECTRICAL',
  'PLUMBING',
  'INTERNET',
  'CLEANLINESS',
  'FURNITURE',
  'OTHER'
]

export const CATEGORY_LABELS = {
  ELECTRICAL: 'Electrical',
  PLUMBING: 'Plumbing',
  INTERNET: 'Wi-Fi',
  CLEANLINESS: 'Cleaning',
  FURNITURE: 'Furniture',
  OTHER: 'Other'
}

export const categoryLabel = (c) => CATEGORY_LABELS[c] || c || 'Other'

export const label = (s) => (s ? s.replace(/_/g, ' ').toLowerCase().replace(/^\w/, (c) => c.toUpperCase()) : '')

export const ANNOUNCEMENT_PRIORITIES = ['LOW', 'NORMAL', 'HIGH', 'URGENT']

export const priorityLabel = (p) => (p ? p.toLowerCase().replace(/^\w/, (c) => c.toUpperCase()) : 'Normal')
