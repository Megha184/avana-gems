import { api } from './client'
import type { PageResponse } from './catalog'

export interface BlogPostSummary {
  id: number
  slug: string
  title: string
  category: string
  excerpt: string
  coverImageUrl: string | null
  publishedAt: string
}

export interface BlogPostDetail extends BlogPostSummary {
  body: string
}

export function listBlogPosts(params: { page?: number; size?: number } = {}): Promise<PageResponse<BlogPostSummary>> {
  const q = new URLSearchParams()
  if (params.page !== undefined) q.set('page', String(params.page))
  if (params.size !== undefined) q.set('size', String(params.size))
  const qs = q.toString()
  return api<PageResponse<BlogPostSummary>>(`/api/blog${qs ? `?${qs}` : ''}`)
}

export function getBlogPost(slug: string): Promise<BlogPostDetail> {
  return api<BlogPostDetail>(`/api/blog/${slug}`)
}
