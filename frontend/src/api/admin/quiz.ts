import { api } from '../client'
import { queryString } from './query'

/**
 * Admin quiz clients, mirroring AdminQuizController (`/api/admin/quiz`).
 * Types match the backend DTOs (AdminQuizDto, QuestionWriteRequest,
 * ResultWriteRequest, SubmissionDto). Errors surface as ApiClientError with
 * the backend's `{code, message}` body.
 */

export interface AdminOption {
  id: number
  label: string
  resultKey: string
  sortOrder: number
}

export interface AdminQuestion {
  id: number
  prompt: string
  sortOrder: number
  active: boolean
  options: AdminOption[]
}

export interface AdminResult {
  id: number
  resultKey: string
  title: string
  description: string
  ctaLabel: string | null
  ctaHref: string | null
  imageUrl: string | null
  sortOrder: number
  active: boolean
}

export interface AdminQuizConfig {
  questions: AdminQuestion[]
  results: AdminResult[]
}

export interface OptionWrite {
  label: string
  resultKey: string
  sortOrder: number
}

export interface QuestionWriteRequest {
  id: number | null
  prompt: string
  sortOrder: number
  active: boolean
  options: OptionWrite[]
}

export interface ResultWriteRequest {
  resultKey: string
  title: string
  description: string
  ctaLabel: string | null
  ctaHref: string | null
  imageUrl: string | null
  sortOrder: number
  active: boolean
}

export interface SubmissionDto {
  id: number
  resultKey: string
  email: string
  createdAt: string
}

/** Full config: every question (with options) and every result. */
export function getAdminQuizConfig(): Promise<AdminQuizConfig> {
  return api<AdminQuizConfig>('/api/admin/quiz')
}

/** Creates (id null) or replaces (id set) a question and its options. */
export function upsertQuizQuestion(req: QuestionWriteRequest): Promise<void> {
  return api<void>('/api/admin/quiz/questions', { method: 'PUT', body: req })
}

export function deleteQuizQuestion(id: number): Promise<void> {
  return api<void>(`/api/admin/quiz/questions/${id}`, { method: 'DELETE' })
}

/** Creates or replaces a result by resultKey. */
export function upsertQuizResult(req: ResultWriteRequest): Promise<void> {
  return api<void>('/api/admin/quiz/results', { method: 'PUT', body: req })
}

export function deleteQuizResult(resultKey: string): Promise<void> {
  return api<void>(`/api/admin/quiz/results/${encodeURIComponent(resultKey)}`, { method: 'DELETE' })
}

/** Recent submissions for leads/analytics (default 50). */
export function listQuizSubmissions(limit = 50): Promise<SubmissionDto[]> {
  return api<SubmissionDto[]>(`/api/admin/quiz/submissions${queryString({ limit })}`)
}
