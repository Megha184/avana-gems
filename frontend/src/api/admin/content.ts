import { api } from '../client'

/**
 * Admin content block clients, mirroring AdminContentController
 * (`/api/admin/content`). Upsert is keyed by `blockKey` in the request body.
 * Errors surface as ApiClientError with the backend's `{code, message}` body.
 */

export type ContentBlockType = 'TRUST_STRIP' | 'TESTIMONIAL' | 'FAQ' | 'RICH_TEXT'

export interface ContentBlockDto {
  id: number
  blockKey: string
  type: ContentBlockType
  /** Free-form JSON payload; shape is validated per type by the backend. */
  payload: unknown
  sortOrder: number
  active: boolean
  updatedAt: string
}

export interface ContentBlockWriteRequest {
  blockKey: string
  type: ContentBlockType
  payload: unknown
  sortOrder: number
  active: boolean
}

/** All blocks including inactive ones. */
export function listContentBlocks(): Promise<ContentBlockDto[]> {
  return api<ContentBlockDto[]>('/api/admin/content')
}

/** Creates or replaces the block identified by `req.blockKey`. */
export function upsertContentBlock(req: ContentBlockWriteRequest): Promise<ContentBlockDto> {
  return api<ContentBlockDto>('/api/admin/content', { method: 'PUT', body: req })
}

export function deleteContentBlock(blockKey: string): Promise<void> {
  return api<void>(`/api/admin/content/${encodeURIComponent(blockKey)}`, { method: 'DELETE' })
}
