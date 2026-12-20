import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import {
  addToCart,
  getCart,
  removeCartItem,
  updateCartItem,
  type Cart,
  type CartItem,
} from '../api/cart'
import { useAuth } from '../auth/AuthContext'

export type GuestCartItemMeta = Omit<CartItem, 'qty' | 'lineTotal' | 'variantId'>

interface CartContextValue {
  cart: Cart | null
  itemCount: number
  loading: boolean
  refresh: () => Promise<void>
  add: (variantId: number, qty: number, meta?: GuestCartItemMeta) => Promise<boolean>
  update: (variantId: number, qty: number) => Promise<void>
  remove: (variantId: number) => Promise<void>
  clearGuestCart?: () => void
}

const GUEST_CART_STORAGE_KEY = 'avna_guest_cart'
const CartContext = createContext<CartContextValue | null>(null)

function buildCartFromItems(items: CartItem[]): Cart {
  const itemCount = items.reduce((sum, item) => sum + item.qty, 0)
  const subtotal = items.reduce((sum, item) => sum + item.lineTotal, 0)
  return { items, itemCount, subtotal }
}

function readGuestItems(): CartItem[] {
  try {
    const raw = localStorage.getItem(GUEST_CART_STORAGE_KEY)
    if (!raw) return []
    const parsed = JSON.parse(raw)
    return Array.isArray(parsed) ? (parsed as CartItem[]) : []
  } catch {
    return []
  }
}

function writeGuestItems(items: CartItem[]): Cart | null {
  try {
    if (items.length === 0) localStorage.removeItem(GUEST_CART_STORAGE_KEY)
    else localStorage.setItem(GUEST_CART_STORAGE_KEY, JSON.stringify(items))
  } catch {
    // ignore storage quota errors; in-memory state still updates
  }
  return items.length > 0 ? buildCartFromItems(items) : null
}

export function CartProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  const [cart, setCart] = useState<Cart | null>(null)
  const [loading, setLoading] = useState(false)

  const refresh = useCallback(async () => {
    if (!user) {
      const guestItems = readGuestItems()
      setCart(guestItems.length > 0 ? buildCartFromItems(guestItems) : null)
      return
    }
    setLoading(true)
    try {
      const guestItems = readGuestItems()
      if (guestItems.length > 0) {
        for (const item of guestItems) {
          await addToCart(item.variantId, item.qty)
        }
        writeGuestItems([])
      }
      setCart(await getCart())
    } catch {
      setCart(null)
    } finally {
      setLoading(false)
    }
  }, [user])

  useEffect(() => {
    refresh()
  }, [refresh])

  const add = useCallback(
    async (variantId: number, qty: number, meta?: GuestCartItemMeta) => {
      if (!user) {
        if (!meta) return false
        const items = readGuestItems()
        const existing = items.find((i) => i.variantId === variantId)
        if (existing) {
          const nextQty = Math.min(existing.qty + qty, existing.stockQty)
          existing.qty = nextQty
          existing.lineTotal = existing.unitSellingPrice * nextQty
        } else {
          const clampedQty = Math.min(qty, meta.stockQty)
          if (clampedQty <= 0) return false
          items.push({
            ...meta,
            variantId,
            qty: clampedQty,
            lineTotal: meta.unitSellingPrice * clampedQty,
          })
        }
        setCart(writeGuestItems(items))
        return true
      }
      try {
        setCart(await addToCart(variantId, qty))
        return true
      } catch {
        // state is left unchanged; caller decides how to surface the failure
        return false
      }
    },
    [user],
  )

  const update = useCallback(
    async (variantId: number, qty: number) => {
      if (!user) {
        const items = readGuestItems()
          .map((item) =>
            item.variantId === variantId
              ? {
                  ...item,
                  qty: Math.max(1, Math.min(qty, item.stockQty)),
                  lineTotal: item.unitSellingPrice * Math.max(1, Math.min(qty, item.stockQty)),
                }
              : item,
          )
        setCart(writeGuestItems(items))
        return
      }
      try {
        setCart(await updateCartItem(variantId, qty))
      } catch {
        // swallow: avoid unhandled rejection; state is left unchanged
      }
    },
    [user],
  )

  const remove = useCallback(
    async (variantId: number) => {
      if (!user) {
        const items = readGuestItems().filter((item) => item.variantId !== variantId)
        setCart(writeGuestItems(items))
        return
      }
      try {
        setCart(await removeCartItem(variantId))
      } catch {
        // swallow: avoid unhandled rejection; state is left unchanged
      }
    },
    [user],
  )

  const clearGuestCart = useCallback(() => {
    setCart(writeGuestItems([]))
  }, [])

  return (
    <CartContext.Provider
      value={{ cart, itemCount: cart?.itemCount ?? 0, loading, refresh, add, update, remove, clearGuestCart }}
    >
      {children}
    </CartContext.Provider>
  )
}

export function useCart(): CartContextValue {
  const ctx = useContext(CartContext)
  if (!ctx) throw new Error('useCart must be used within CartProvider')
  return ctx
}
