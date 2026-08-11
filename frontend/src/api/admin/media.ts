import { ApiClientError, fetchWithAuthRetry } from '../client'

export interface UploadResponse {
  url: string
  fileName: string
}

/**
 * Uploads an image or video file to /api/admin/media (admin-only) and returns the
 * public URL it is served at. Uses multipart/form-data — we must NOT set a JSON
 * Content-Type header, so this bypasses the JSON `api<T>` helper and posts FormData
 * directly (the browser sets the multipart boundary), while still reusing the shared
 * Bearer-auth + 401-refresh behaviour.
 */
export async function uploadMedia(file: File): Promise<UploadResponse> {
  const form = new FormData()
  form.append('file', file)
  const res = await fetchWithAuthRetry('/api/admin/media', { method: 'POST', body: form })
  if (!res.ok) {
    const body = await res.json().catch(() => ({ code: 'UNKNOWN', message: res.statusText }))
    throw new ApiClientError(body.code ?? 'UNKNOWN', body.message ?? '', res.status)
  }
  return (await res.json()) as UploadResponse
}
