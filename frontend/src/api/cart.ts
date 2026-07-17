import { api } from './client'

export interface CartItem {
  variantId: number
  productName: string
  productSlug: string
  variantLabel: string
  sku: string
  unitMrp: number
  unitSellingPrice: number
  qty: number
  stockQty: number
  lineTotal: number
  inStock: boolean
}

export interface Cart {
  items: CartItem[]
  itemCount: number
  subtotal: number
}

export function getCart(): Promise<Cart> {
  return api<Cart>('/api/cart')
}

export function addToCart(variantId: number, qty: number): Promise<Cart> {
  return api<Cart>('/api/cart/items', { method: 'POST', body: { variantId, qty } })
}

export function updateCartItem(variantId: number, qty: number): Promise<Cart> {
  return api<Cart>(`/api/cart/items/${variantId}`, { method: 'PATCH', body: { qty } })
}

export function removeCartItem(variantId: number): Promise<Cart> {
  return api<Cart>(`/api/cart/items/${variantId}`, { method: 'DELETE' })
}
