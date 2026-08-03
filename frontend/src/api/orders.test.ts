import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from './client'
import {
  createAddress,
  deleteAddress,
  downloadInvoice,
  getOrder,
  getQuote,
  listAddresses,
  listOrders,
  placeOrder,
} from './orders'

vi.mock('./client', () => ({
  api: vi.fn(),
  fetchWithAuthRetry: vi.fn(),
  tokenStore: { get: vi.fn() },
  ApiClientError: class ApiClientError extends Error {
    code: string
    status: number
    constructor(code: string, message: string, status: number) {
      super(message)
      this.code = code
      this.status = status
    }
  },
}))

describe('orders api', () => {
  beforeEach(() => vi.clearAllMocks())

  it('listAddresses GETs /api/addresses', async () => {
    ;(client.api as any).mockResolvedValue([])
    await listAddresses()
    expect(client.api).toHaveBeenCalledWith('/api/addresses')
  })

  it('createAddress POSTs the input', async () => {
    ;(client.api as any).mockResolvedValue({ id: 1 })
    const input = {
      name: 'Jane',
      line1: '1 Main St',
      city: 'Mumbai',
      state: 'MH',
      pincode: '400001',
      phone: '9999999999',
      makeDefault: false,
    }
    await createAddress(input)
    expect(client.api).toHaveBeenCalledWith('/api/addresses', { method: 'POST', body: input })
  })

  it('deleteAddress DELETEs by id', async () => {
    ;(client.api as any).mockResolvedValue(undefined)
    await deleteAddress(7)
    expect(client.api).toHaveBeenCalledWith('/api/addresses/7', { method: 'DELETE' })
  })

  it('getQuote POSTs paymentMode', async () => {
    ;(client.api as any).mockResolvedValue({ items: [], breakdown: {} })
    await getQuote('COD')
    expect(client.api).toHaveBeenCalledWith('/api/checkout/quote', { method: 'POST', body: { paymentMode: 'COD' } })
  })

  it('getQuote includes couponCode when provided', async () => {
    ;(client.api as any).mockResolvedValue({ items: [], breakdown: {} })
    await getQuote('COD', 'SOULSTAR10')
    expect(client.api).toHaveBeenCalledWith('/api/checkout/quote', {
      method: 'POST',
      body: { paymentMode: 'COD', couponCode: 'SOULSTAR10' },
    })
  })

  it('placeOrder POSTs addressId+paymentMode', async () => {
    ;(client.api as any).mockResolvedValue({ id: 1 })
    await placeOrder(3, 'ONLINE')
    expect(client.api).toHaveBeenCalledWith('/api/orders', {
      method: 'POST',
      body: { addressId: 3, paymentMode: 'ONLINE' },
    })
  })

  it('placeOrder includes couponCode when provided', async () => {
    ;(client.api as any).mockResolvedValue({ id: 1 })
    await placeOrder(3, 'ONLINE', 'SOULSTAR10')
    expect(client.api).toHaveBeenCalledWith('/api/orders', {
      method: 'POST',
      body: { addressId: 3, paymentMode: 'ONLINE', couponCode: 'SOULSTAR10' },
    })
  })

  it('listOrders GETs /api/orders', async () => {
    ;(client.api as any).mockResolvedValue([])
    await listOrders()
    expect(client.api).toHaveBeenCalledWith('/api/orders')
  })

  it('getOrder GETs /api/orders/{id}', async () => {
    ;(client.api as any).mockResolvedValue({ id: 9 })
    await getOrder(9)
    expect(client.api).toHaveBeenCalledWith('/api/orders/9')
  })

  describe('downloadInvoice', () => {
    it('fetches the invoice via fetchWithAuthRetry (shared 401-refresh-retry) and returns the blob', async () => {
      const blob = new Blob(['%PDF-1.4'], { type: 'application/pdf' })
      ;(client.fetchWithAuthRetry as any).mockResolvedValue({ ok: true, blob: () => Promise.resolve(blob) })

      const result = await downloadInvoice(9)

      expect(client.fetchWithAuthRetry).toHaveBeenCalledWith('/api/orders/9/invoice')
      expect(result).toBe(blob)
    })

    it('throws an ApiClientError with the backend code/message on a hard failure', async () => {
      ;(client.fetchWithAuthRetry as any).mockResolvedValue({
        ok: false,
        status: 409,
        json: () => Promise.resolve({ code: 'INVOICE_NOT_READY', message: 'Invoice is not available yet.' }),
      })

      await expect(downloadInvoice(9)).rejects.toMatchObject({
        code: 'INVOICE_NOT_READY',
        message: 'Invoice is not available yet.',
        status: 409,
      })
    })
  })
})
