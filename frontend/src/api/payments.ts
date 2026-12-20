import { api } from './client'

/** Mirrors the backend PaymentInitResponse — carries only the public key id. */
export interface PaymentInit {
  orderId: number
  razorpayOrderId: string
  keyId: string
  amountPaise: number
  currency: string
}

export interface VerifyPaymentInput {
  razorpayOrderId: string
  razorpayPaymentId: string
  razorpaySignature: string
}

export interface VerifyPaymentResult {
  status: string
}

export function verifyPayment(input: VerifyPaymentInput): Promise<VerifyPaymentResult> {
  return api<VerifyPaymentResult>('/api/payments/verify', { method: 'POST', body: input })
}

export function getOrderPaymentInit(orderId: number): Promise<PaymentInit> {
  return api<PaymentInit>(`/api/orders/${orderId}/payment-init`)
}

export function getGuestOrderPaymentInit(orderId: number, token: string): Promise<PaymentInit> {
  return api<PaymentInit>(`/api/guest/orders/${orderId}/payment-init?token=${encodeURIComponent(token)}`)
}

export interface GuestVerifyPaymentInput {
  orderId: number
  guestToken: string
  razorpayOrderId: string
  razorpayPaymentId: string
  razorpaySignature: string
}

export function verifyGuestPayment(input: GuestVerifyPaymentInput): Promise<VerifyPaymentResult> {
  return api<VerifyPaymentResult>('/api/guest/payments/verify', { method: 'POST', body: input })
}
