import { api } from './client'

/**
 * Public content block client, mirroring ContentController (`GET /api/content`).
 * The endpoint is unauthenticated and returns only active blocks, grouped by
 * type and ordered by ascending sort order (ties broken by block key).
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

export interface TrustStripItem {
  icon: string
  label: string
}

export interface TrustStripPayload {
  items: TrustStripItem[]
}

export interface TestimonialPayload {
  author: string
  quote: string
  rating: number
}

export interface FaqPayload {
  question: string
  answer: string
}

/** RICH_TEXT payload; backend sanitizes the HTML before publishing. */
export interface FounderPayload {
  html: string
}

/** Active blocks grouped by type; types with no active blocks are absent. */
export type PublishedContent = Partial<Record<ContentBlockType, ContentBlockDto[]>>

export function getPublishedContent(): Promise<PublishedContent> {
  return api<PublishedContent>('/api/content')
}
