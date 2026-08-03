import { api } from '../client'
import type { PageResponse } from '../catalog'
import { queryString } from './query'

/**
 * Admin review moderation clients, mirroring AdminReviewController
 * (`/api/admin/reviews`). Errors surface as ApiClientError with the backend's
 * `{code, message}` body.
 */

export type ReviewStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface ReviewDto {
  id: number
  productId: number
  orderId: number
  rating: number
  title: string | null
  body: string | null
  status: ReviewStatus
  createdAt: string
}

export interface ReviewListParams {
  status?: ReviewStatus
  page?: number
  size?: number
}

/** Moderation queue, optionally filtered by status, paginated. */
export function listReviews(params: ReviewListParams = {}): Promise<PageResponse<ReviewDto>> {
  return api<PageResponse<ReviewDto>>(`/api/admin/reviews${queryString({ ...params })}`)
}

/** Approve or reject a PENDING review. */
export function moderateReview(
  id: number,
  decision: Extract<ReviewStatus, 'APPROVED' | 'REJECTED'>,
): Promise<ReviewDto> {
  return api<ReviewDto>(`/api/admin/reviews/${id}/moderate`, {
    method: 'POST',
    body: { decision },
  })
}
