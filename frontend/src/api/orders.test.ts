import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from './client'
import {
  createAddress,
  deleteAddress,
  getOrder,
  getQuote,
  listAddresses,
  listOrders,
  placeOrder,
} from './orders'

vi.mock('./client', () => ({ api: vi.fn(), tokenStore: { get: vi.fn() } }))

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

  it('placeOrder POSTs addressId+paymentMode', async () => {
    ;(client.api as any).mockResolvedValue({ id: 1 })
    await placeOrder(3, 'ONLINE')
    expect(client.api).toHaveBeenCalledWith('/api/orders', {
      method: 'POST',
      body: { addressId: 3, paymentMode: 'ONLINE' },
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
})
