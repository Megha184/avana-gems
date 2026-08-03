import { api } from './client'

/**
 * Public/customer review clients (`ReviewController` — `/api/products/{slug}/reviews`,
 * `/api/reviews`, `/api/reviews/reviewable`). Errors surface as ApiClientError with the
 * backend's `{code, message}` body.
 */

export interface ReviewDto {
  id: number
  productId: number
  orderId: number
  rating: number
  title: string | null
  body: string | null
  createdAt: string
}

export interface ReviewableItemDto {
  orderId: number
  productId: number
  productSlug: string
  productName: string
  variantLabel: string
  sku: string
  orderCreatedAt: string
}

export interface CreateReviewRequest {
  productId: number
  orderId: number
  rating: number
  title?: string
  body?: string
}

/** Approved reviews for a product, newest first. */
export function listProductReviews(slug: string): Promise<ReviewDto[]> {
  return api<ReviewDto[]>(`/api/products/${slug}/reviews`)
}

/** Creates a review for a delivered/settled order item not yet reviewed. */
export function createReview(req: CreateReviewRequest): Promise<ReviewDto> {
  return api<ReviewDto>('/api/reviews', { method: 'POST', body: req })
}

/** The current user's delivered/settled items not yet reviewed. */
export function listReviewable(): Promise<ReviewableItemDto[]> {
  return api<ReviewableItemDto[]>('/api/reviews/reviewable')
}
