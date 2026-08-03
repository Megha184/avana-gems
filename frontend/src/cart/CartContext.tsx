import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { addToCart, getCart, removeCartItem, updateCartItem, type Cart } from '../api/cart'
import { useAuth } from '../auth/AuthContext'

interface CartContextValue {
  cart: Cart | null
  itemCount: number
  loading: boolean
  refresh: () => Promise<void>
  add: (variantId: number, qty: number) => Promise<boolean>
  update: (variantId: number, qty: number) => Promise<void>
  remove: (variantId: number) => Promise<void>
}

const CartContext = createContext<CartContextValue | null>(null)

export function CartProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  const [cart, setCart] = useState<Cart | null>(null)
  const [loading, setLoading] = useState(false)

  const refresh = useCallback(async () => {
    if (!user) {
      setCart(null)
      return
    }
    setLoading(true)
    try {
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

  const add = useCallback(async (variantId: number, qty: number) => {
    try {
      setCart(await addToCart(variantId, qty))
      return true
    } catch {
      // state is left unchanged; caller decides how to surface the failure
      return false
    }
  }, [])

  const update = useCallback(async (variantId: number, qty: number) => {
    try {
      setCart(await updateCartItem(variantId, qty))
    } catch {
      // swallow: avoid unhandled rejection; state is left unchanged
    }
  }, [])

  const remove = useCallback(async (variantId: number) => {
    try {
      setCart(await removeCartItem(variantId))
    } catch {
      // swallow: avoid unhandled rejection; state is left unchanged
    }
  }, [])

  return (
    <CartContext.Provider
      value={{ cart, itemCount: cart?.itemCount ?? 0, loading, refresh, add, update, remove }}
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
