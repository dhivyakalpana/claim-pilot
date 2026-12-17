let token = sessionStorage.getItem('cp_token') || ''

export const auth = {
  get token() { return token },
  set(t) { token = t; t ? sessionStorage.setItem('cp_token', t) : sessionStorage.removeItem('cp_token') },
}

async function request(path, options = {}) {
  const res = await fetch(path, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    },
  })
  if (!res.ok) {
    let msg = `Request failed (${res.status})`
    try { const b = await res.json(); msg = b.detail || b.message || msg } catch { /* ignore */ }
    const err = new Error(msg); err.status = res.status; throw err
  }
  return res.json()
}

export const api = {
  login: (username, password) => request('/api/auth/login', { method: 'POST', body: JSON.stringify({ username, password }) }),
  register: (username, password) => request('/api/auth/register', { method: 'POST', body: JSON.stringify({ username, password }) }),
  claims: () => request('/api/claims'),
  claim: (id) => request(`/api/claims/${id}`),
  submit: (body) => request('/api/claims', { method: 'POST', body: JSON.stringify(body) }),
  review: (id, approve, note) => request(`/api/claims/${id}/review`, { method: 'PUT', body: JSON.stringify({ approve, note }) }),
  streamUrl: () => `/api/claims/stream?token=${encodeURIComponent(token)}`,
}
