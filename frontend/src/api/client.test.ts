import { afterEach, describe, expect, it, vi } from 'vitest'
import { api, fetchWithAuthRetry, tokenStore } from './client'

if (typeof localStorage === 'undefined') {
  const store = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (k: string) => store.get(k) ?? null,
    setItem: (k: string, v: string) => void store.set(k, v),
    removeItem: (k: string) => void store.delete(k),
  })
}

describe('api client', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    tokenStore.clear()
  })

  it('attaches bearer token when present', async () => {
    tokenStore.set({ accessToken: 'AT', refreshToken: 'RT' })
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ ok: true }), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    await api('/api/auth/me')

    const headers = fetchMock.mock.calls[0][1].headers as Record<string, string>
    expect(headers['Authorization']).toBe('Bearer AT')
  })

  it('throws ApiClientError with code from body on failure', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ code: 'EMAIL_TAKEN', message: 'taken' }), { status: 409 })))

    await expect(api('/api/auth/register', { method: 'POST', body: {} }))
      .rejects.toMatchObject({ code: 'EMAIL_TAKEN', status: 409 })
  })

  it('resolves to undefined on 204 No Content without parsing JSON', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 204 })))

    await expect(api('/api/addresses/1', { method: 'DELETE' })).resolves.toBeUndefined()
  })

  it('refreshes once on 401 then retries original request', async () => {
    tokenStore.set({ accessToken: 'STALE', refreshToken: 'RT' })
    const fetchMock = vi.fn()
      // original request -> 401
      .mockResolvedValueOnce(new Response(JSON.stringify({ code: 'UNAUTHENTICATED', message: '' }), { status: 401 }))
      // refresh call -> new pair
      .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'FRESH', refreshToken: 'RT2', user: {} }), { status: 200 }))
      // retried request -> 200
      .mockResolvedValueOnce(new Response(JSON.stringify({ email: 'x' }), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const result = await api<{ email: string }>('/api/auth/me')

    expect(result.email).toBe('x')
    expect(tokenStore.get()?.accessToken).toBe('FRESH')
    expect(fetchMock).toHaveBeenCalledTimes(3)
  })

  it('fetchWithAuthRetry refreshes once on 401 then retries, for callers that need a raw Response (e.g. blob downloads)', async () => {
    tokenStore.set({ accessToken: 'STALE', refreshToken: 'RT' })
    const fetchMock = vi.fn()
      // original request -> 401
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      // refresh call -> new pair
      .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'FRESH', refreshToken: 'RT2', user: {} }), { status: 200 }))
      // retried request -> 200 with a non-JSON body
      .mockResolvedValueOnce(new Response('%PDF-1.4', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const res = await fetchWithAuthRetry('/api/orders/9/invoice')

    expect(res.status).toBe(200)
    expect(tokenStore.get()?.accessToken).toBe('FRESH')
    expect(fetchMock).toHaveBeenCalledTimes(3)
    const retriedHeaders = fetchMock.mock.calls[2][1].headers as Record<string, string>
    expect(retriedHeaders['Authorization']).toBe('Bearer FRESH')
  })

  it('fetchWithAuthRetry does not retry beyond once and surfaces a hard failure', async () => {
    tokenStore.clear()
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 409 })))

    const res = await fetchWithAuthRetry('/api/orders/9/invoice')

    expect(res.ok).toBe(false)
    expect(res.status).toBe(409)
  })
})
