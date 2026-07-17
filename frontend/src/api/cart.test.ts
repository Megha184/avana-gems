import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from './client'
import { addToCart, getCart, removeCartItem, updateCartItem } from './cart'

vi.mock('./client', () => ({ api: vi.fn(), tokenStore: { get: vi.fn() } }))

describe('cart api', () => {
  beforeEach(() => vi.clearAllMocks())

  it('getCart GETs /api/cart', async () => {
    ;(client.api as any).mockResolvedValue({ items: [], itemCount: 0, subtotal: 0 })
    await getCart()
    expect(client.api).toHaveBeenCalledWith('/api/cart')
  })

  it('addToCart POSTs variantId+qty', async () => {
    ;(client.api as any).mockResolvedValue({ items: [], itemCount: 0, subtotal: 0 })
    await addToCart(5, 2)
    expect(client.api).toHaveBeenCalledWith('/api/cart/items', { method: 'POST', body: { variantId: 5, qty: 2 } })
  })

  it('updateCartItem PATCHes qty', async () => {
    ;(client.api as any).mockResolvedValue({ items: [], itemCount: 0, subtotal: 0 })
    await updateCartItem(5, 3)
    expect(client.api).toHaveBeenCalledWith('/api/cart/items/5', { method: 'PATCH', body: { qty: 3 } })
  })

  it('removeCartItem DELETEs the item', async () => {
    ;(client.api as any).mockResolvedValue({ items: [], itemCount: 0, subtotal: 0 })
    await removeCartItem(5)
    expect(client.api).toHaveBeenCalledWith('/api/cart/items/5', { method: 'DELETE' })
  })
})
