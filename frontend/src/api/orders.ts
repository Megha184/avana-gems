import type { CartItem } from './cart'
import { api, fetchWithAuthRetry, ApiClientError } from './client'
import type { PaymentInit } from './payments'

export type PaymentMode = 'COD' | 'ONLINE'

export interface Address {
  id: number
  name: string
  line1: string
  line2: string | null
  city: string
  state: string
  pincode: string
  phone: string
  isDefault: boolean
}

export interface AddressInput {
  name: string
  line1: string
  line2?: string
  city: string
  state: string
  pincode: string
  phone: string
  makeDefault: boolean
}

export interface PriceBreakdown {
  subtotal: number
  gstAmount: number
  codFee: number
  prepaidDiscount: number
  couponDiscount: number
  total: number
  codAllowed: boolean
}

export interface CheckoutQuote {
  items: CartItem[]
  breakdown: PriceBreakdown
}

export interface OrderItem {
  productName: string
  variantLabel: string
  sku: string
  qty: number
  unitMrp: number
  unitSellingPrice: number
  lineTotal: number
}

export interface ShipTo {
  name: string
  line1: string
  line2: string | null
  city: string
  state: string
  pincode: string
  phone: string
}

export interface Order {
  id: number
  status: string
  paymentMode: PaymentMode
  subtotal: number
  couponCode?: string | null
  couponDiscount?: number
  gstAmount: number
  codFee: number
  prepaidDiscount: number
  total: number
  shipTo: ShipTo
  items: OrderItem[]
  createdAt: string
}

export interface OrderSummary {
  id: number
  status: string
  paymentMode: PaymentMode
  total: number
  itemCount: number
  createdAt: string
}

export function listAddresses(): Promise<Address[]> {
  return api<Address[]>('/api/addresses')
}

export function createAddress(input: AddressInput): Promise<Address> {
  return api<Address>('/api/addresses', { method: 'POST', body: input })
}

export function deleteAddress(id: number): Promise<void> {
  return api<void>(`/api/addresses/${id}`, { method: 'DELETE' })
}

export function getQuote(paymentMode: PaymentMode, couponCode?: string): Promise<CheckoutQuote> {
  return api<CheckoutQuote>('/api/checkout/quote', {
    method: 'POST',
    body: couponCode ? { paymentMode, couponCode } : { paymentMode },
  })
}

export interface OrderCreateResponse {
  order: Order
  /** Present only for ONLINE orders — the Razorpay init fields (public key id only). */
  payment?: PaymentInit
}

export function placeOrder(
  addressId: number,
  paymentMode: PaymentMode,
  couponCode?: string,
): Promise<OrderCreateResponse> {
  return api<OrderCreateResponse>('/api/orders', {
    method: 'POST',
    body: couponCode ? { addressId, paymentMode, couponCode } : { addressId, paymentMode },
  })
}

export function listOrders(): Promise<OrderSummary[]> {
  return api<OrderSummary[]>('/api/orders')
}

export function getOrder(id: number): Promise<Order> {
  return api<Order>(`/api/orders/${id}`)
}

const INVOICE_ENDPOINT = (id: number) => `/api/orders/${id}/invoice`

/**
 * Downloads the order invoice PDF. Bypasses the shared `api<T>` client (which
 * always parses JSON) since this response is `application/pdf` — but reuses
 * `fetchWithAuthRetry` for the same Bearer-auth header and 401-refresh-retry
 * behavior the client applies.
 */
export async function downloadInvoice(id: number): Promise<Blob> {
  const res = await fetchWithAuthRetry(INVOICE_ENDPOINT(id))
  if (!res.ok) {
    const body = await res.json().catch(() => ({ code: 'UNKNOWN', message: res.statusText }))
    throw new ApiClientError(body.code ?? 'UNKNOWN', body.message ?? '', res.status)
  }
  return res.blob()
}

export interface GuestItemInput {
  variantId: number
  qty: number
}

export interface GuestAddressInput {
  name: string
  line1: string
  line2?: string
  city: string
  state: string
  pincode: string
  phone: string
}

export interface GuestOrderCreateResponse {
  order: Order
  payment?: PaymentInit
  guestToken: string
}

export function getGuestQuote(
  items: GuestItemInput[],
  paymentMode: PaymentMode,
  couponCode?: string,
): Promise<CheckoutQuote> {
  return api<CheckoutQuote>('/api/guest/checkout/quote', {
    method: 'POST',
    body: couponCode ? { items, paymentMode, couponCode } : { items, paymentMode },
  })
}

export function placeGuestOrder(
  email: string,
  address: GuestAddressInput,
  items: GuestItemInput[],
  paymentMode: PaymentMode,
  couponCode?: string,
): Promise<GuestOrderCreateResponse> {
  return api<GuestOrderCreateResponse>('/api/guest/orders', {
    method: 'POST',
    body: couponCode
      ? { email, address, items, paymentMode, couponCode }
      : { email, address, items, paymentMode },
  })
}

export function getGuestOrder(id: number, token: string): Promise<Order> {
  return api<Order>(`/api/guest/orders/${id}?token=${encodeURIComponent(token)}`)
}

export async function downloadGuestInvoice(id: number, token: string): Promise<Blob> {
  const res = await fetch(`/api/guest/orders/${id}/invoice?token=${encodeURIComponent(token)}`)
  if (!res.ok) {
    const body = await res.json().catch(() => ({ code: 'UNKNOWN', message: res.statusText }))
    throw new ApiClientError(body.code ?? 'UNKNOWN', body.message ?? '', res.status)
  }
  return res.blob()
}
