import { api } from '../client'
import type { BlogPostDetail } from '../blog'

/**
 * Admin blog clients. Mirrors AdminBlogController (`/api/admin/blog`).
 * Errors surface as ApiClientError with the backend's `{code, message}` body.
 */

export interface AdminBlogPost extends BlogPostDetail {
  active: boolean
  createdAt: string
}

export interface BlogPostWriteRequest {
  slug: string
  title: string
  category: string
  excerpt: string
  body: string
  coverImageUrl?: string | null
  active: boolean
  publishedAt?: string | null
}

export function listAdminBlogPosts(): Promise<AdminBlogPost[]> {
  return api<AdminBlogPost[]>('/api/admin/blog')
}

export function createBlogPost(req: BlogPostWriteRequest): Promise<AdminBlogPost> {
  return api<AdminBlogPost>('/api/admin/blog', { method: 'POST', body: req })
}

export function updateBlogPost(id: number, req: BlogPostWriteRequest): Promise<AdminBlogPost> {
  return api<AdminBlogPost>(`/api/admin/blog/${id}`, { method: 'PUT', body: req })
}

export function deleteBlogPost(id: number): Promise<void> {
  return api<void>(`/api/admin/blog/${id}`, { method: 'DELETE' })
}
