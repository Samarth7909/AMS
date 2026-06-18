const BASE = ''

async function getCsrf() {
  const meta = document.querySelector('meta[name="_csrf"]')
  const header = document.querySelector('meta[name="_csrf_header"]')
  return {
    token: meta?.content || '',
    headerName: header?.content || 'X-CSRF-TOKEN',
  }
}

async function request(method, url, body) {
  const { token, headerName } = await getCsrf()
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers[headerName] = token
  const res = await fetch(BASE + url, {
    method,
    headers,
    credentials: 'include',
    body: body ? JSON.stringify(body) : undefined,
  })
  if (res.status === 401) {
    window.location.href = '/react/#/login'
    return null
  }
  return res
}

export const api = {
  get: (url) => request('GET', url),
  post: (url, body) => request('POST', url, body),
  put: (url, body) => request('PUT', url, body),
  delete: (url) => request('DELETE', url),
}

export async function fetchJson(url) {
  const res = await api.get(url)
  if (!res || !res.ok) return null
  return res.json()
}

export async function postForm(url, formData) {
  const { token, headerName } = await getCsrf()
  const headers = {}
  if (token) headers[headerName] = token
  const res = await fetch(url, {
    method: 'POST',
    headers,
    credentials: 'include',
    body: formData,
  })
  return res
}
