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

interface FetchInit {
  method?: string
  headers?: Record<string, string>
  body?: BodyInit
}

function withAuthHeader(headers?: Record<string, string>): Record<string, string> {
  const tokens = tokenStore.get()
  if (!tokens) return headers ?? {}
  return { ...headers, Authorization: `Bearer ${tokens.accessToken}` }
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

/**
 * Attaches the Bearer auth header and issues the request. On a 401 (other
 * than the refresh endpoint itself) attempts a token refresh and retries the
 * request once. Shared by `api<T>` and any caller that needs a raw
 * `Response` (e.g. non-JSON downloads like the invoice PDF).
 */
export async function fetchWithAuthRetry(path: string, init: FetchInit = {}): Promise<Response> {
  const doFetch = () => fetch(path, { ...init, headers: withAuthHeader(init.headers) })
  let res = await doFetch()
  if (res.status === 401 && !path.startsWith('/api/auth/refresh')) {
    if (await tryRefresh()) {
      res = await doFetch()
    }
  }
  return res
}

export async function api<T>(path: string, options: ApiOptions = {}): Promise<T> {
  const res = await fetchWithAuthRetry(path, {
    method: options.method ?? 'GET',
    headers: { 'Content-Type': 'application/json' },
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  })
  if (!res.ok) {
    const body = await res.json().catch(() => ({ code: 'UNKNOWN', message: res.statusText }))
    throw new ApiClientError(body.code ?? 'UNKNOWN', body.message ?? '', res.status)
  }
  if (res.status === 204 || res.headers?.get('content-length') === '0') {
    return undefined as T
  }
  return (await res.json()) as T
}
