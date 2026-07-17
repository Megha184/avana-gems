export interface TokenPair {
  accessToken: string
  refreshToken: string
}

const STORAGE_KEY = 'avna.tokens'

export const tokenStore = {
  get(): TokenPair | null {
    const raw = localStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as TokenPair) : null
  },
  set(tokens: TokenPair) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(tokens))
  },
  clear() {
    localStorage.removeItem(STORAGE_KEY)
  },
}

export class ApiClientError extends Error {
  code: string
  status: number

  constructor(code: string, message: string, status: number) {
    super(message)
    this.code = code
    this.status = status
  }
}

interface ApiOptions {
  method?: string
  body?: unknown
}

async function rawRequest(path: string, options: ApiOptions): Promise<Response> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' }
  const tokens = tokenStore.get()
  if (tokens) headers['Authorization'] = `Bearer ${tokens.accessToken}`
  return fetch(path, {
    method: options.method ?? 'GET',
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  })
}

async function tryRefresh(): Promise<boolean> {
  const tokens = tokenStore.get()
  if (!tokens) return false
  const res = await fetch('/api/auth/refresh', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken: tokens.refreshToken }),
  })
  if (!res.ok) {
    tokenStore.clear()
    return false
  }
  const body = (await res.json()) as TokenPair
  tokenStore.set({ accessToken: body.accessToken, refreshToken: body.refreshToken })
  return true
}

export async function api<T>(path: string, options: ApiOptions = {}): Promise<T> {
  let res = await rawRequest(path, options)
  if (res.status === 401 && !path.startsWith('/api/auth/refresh')) {
    if (await tryRefresh()) {
      res = await rawRequest(path, options)
    }
  }
  if (!res.ok) {
    const body = await res.json().catch(() => ({ code: 'UNKNOWN', message: res.statusText }))
    throw new ApiClientError(body.code ?? 'UNKNOWN', body.message ?? '', res.status)
  }
  if (res.status === 204 || res.headers?.get('content-length') === '0') {
    return undefined as T
  }
  return (await res.json()) as T
}
