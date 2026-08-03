import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from './client'
import { verifyPayment } from './payments'

vi.mock('./client', () => ({ api: vi.fn(), tokenStore: { get: vi.fn() } }))

describe('payments api', () => {
  beforeEach(() => vi.clearAllMocks())

  it('verifyPayment POSTs the ids and signature to /api/payments/verify', async () => {
    ;(client.api as any).mockResolvedValue({ status: 'PENDING_PAYMENT' })
    const input = {
      razorpayOrderId: 'order_abc123',
      razorpayPaymentId: 'pay_xyz789',
      razorpaySignature: 'deadbeef',
    }
    const result = await verifyPayment(input)
    expect(client.api).toHaveBeenCalledWith('/api/payments/verify', {
      method: 'POST',
      body: input,
    })
    expect(result).toEqual({ status: 'PENDING_PAYMENT' })
  })
})
