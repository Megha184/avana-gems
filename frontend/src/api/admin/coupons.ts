import { api } from '../client'

/**
 * Admin coupon clients, mirroring AdminCouponController (`/api/admin/coupons`).
 * Delete is a soft delete (deactivation). Errors surface as ApiClientError
 * with the backend's `{code, message}` body.
 */

export type CouponType = 'PERCENT' | 'FLAT'

export interface CouponDto {
  id: number
  code: string
  type: CouponType
  value: number
  minOrder: number | null
  validFrom: string | null
  validTo: string | null
  usageLimit: number | null
  perUserLimit?: number | null
  usedCount: number
  active: boolean
  createdAt: string
}

export interface CouponWriteRequest {
  code: string
  type: CouponType
  value: number
  minOrder?: number | null
  validFrom?: string | null
  validTo?: string | null
  usageLimit?: number | null
  perUserLimit?: number | null
}

export function createCoupon(req: CouponWriteRequest): Promise<CouponDto> {
  return api<CouponDto>('/api/admin/coupons', { method: 'POST', body: req })
}

/** All coupons including inactive ones. */
export function listCoupons(): Promise<CouponDto[]> {
  return api<CouponDto[]>('/api/admin/coupons')
}

export function updateCoupon(id: number, req: CouponWriteRequest): Promise<CouponDto> {
  return api<CouponDto>(`/api/admin/coupons/${id}`, { method: 'PUT', body: req })
}

/** Deactivates the coupon (soft delete). */
export function deactivateCoupon(id: number): Promise<void> {
  return api<void>(`/api/admin/coupons/${id}`, { method: 'DELETE' })
}
