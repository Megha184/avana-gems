import { api } from '../client'
import type { PageResponse } from '../catalog'
import type { Order, OrderItem, PaymentMode, ShipTo } from '../orders'
import { queryString } from './query'

/**
 * Admin order clients.
 *
 * Typed to the design's AdminOrderController shape (`/api/admin/orders`):
 * paginated list filterable by status and payment mode, detail including the
 * legal next transitions for the current status, `POST /{id}/transition`, and
 * `POST /{id}/refund`. Errors surface as ApiClientError with the backend's
 * `{code, message}` body.
 */

export type OrderStatus =
  | 'COD_CONFIRMED'
  | 'PENDING_PAYMENT'
  | 'PAID'
  | 'PAYMENT_FAILED'
  | 'EXPIRED'
  | 'CANCELLED'
  | 'FULFILLED'
  | 'SHIPPED'
  | 'DELIVERED'
  | 'RTO_RETURNED'
  | 'COD_SETTLED'
  | 'REFUNDED'

export interface AdminOrderSummary {
  id: number
  status: OrderStatus
  paymentMode: PaymentMode
  total: number
  itemCount: number
  customerEmail: string
  createdAt: string
}

export interface AdminOrderDetail {
  id: number
  status: OrderStatus
  paymentMode: PaymentMode
  subtotal: number
  couponDiscount: number
  gstAmount: number
  codFee: number
  prepaidDiscount: number
  total: number
  shipTo: ShipTo
  items: OrderItem[]
  customerEmail: string
  trackingRef: string | null
  courier: string | null
  needsManualReview: boolean
  needsManualReviewReason: string | null
  createdAt: string
  /** Legal transitions from the current status; empty for terminal statuses. */
  nextTransitions: OrderStatus[]
}

export interface AdminOrderListParams {
  status?: OrderStatus
  paymentMode?: PaymentMode
  page?: number
  size?: number
}

export interface TransitionRequest {
  target: OrderStatus
  /** Required for the FULFILLED -> SHIPPED transition. */
  trackingRef?: string
  /** Required for the FULFILLED -> SHIPPED transition. */
  courier?: string
}

export interface RefundRequest {
  amount?: number
  reason?: string
}

export function listAdminOrders(
  params: AdminOrderListParams = {},
): Promise<PageResponse<AdminOrderSummary>> {
  return api<PageResponse<AdminOrderSummary>>(`/api/admin/orders${queryString({ ...params })}`)
}

export function getAdminOrder(id: number): Promise<AdminOrderDetail> {
  return api<AdminOrderDetail>(`/api/admin/orders/${id}`)
}

export function transitionOrder(id: number, req: TransitionRequest): Promise<Order> {
  return api<Order>(`/api/admin/orders/${id}/transition`, { method: 'POST', body: req })
}

export function refundOrder(id: number, req: RefundRequest = {}): Promise<void> {
  return api<void>(`/api/admin/orders/${id}/refund`, { method: 'POST', body: req })
}
