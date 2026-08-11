// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { CartProvider, useCart } from './CartContext'
import * as cartApi from '../api/cart'
import type { Cart } from '../api/cart'
import * as authContext from '../auth/AuthContext'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

const cart1: Cart = {
  items: [
    {
      variantId: 1,
      productName: 'Rose Quartz Bracelet',
      productSlug: 'rose-quartz-bracelet',
      variantLabel: 'Small',
      sku: 'RQ-S',
      unitMrp: 1999,
      unitSellingPrice: 1499,
      qty: 2,
      stockQty: 10,
      lineTotal: 2998,
      inStock: true,
    },
  ],
  itemCount: 2,
  subtotal: 2998,
}

const cart2: Cart = { ...cart1, itemCount: 3, subtotal: 4497 }

function Probe() {
  const { itemCount, add } = useCart()
  return (
    <div>
      <span data-testid="count">{itemCount}</span>
      <button onClick={() => add(1, 1)}>Add</button>
    </div>
  )
}

function mockAuthed() {
  vi.spyOn(authContext, 'useAuth').mockReturnValue({
    user: { id: 1, name: 'Test User', email: 'test@example.com', role: 'CUSTOMER' },
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  })
}

describe('CartContext', () => {
  it('loads the cart for an authenticated user and reflects itemCount', async () => {
    mockAuthed()
    vi.spyOn(cartApi, 'getCart').mockResolvedValue(cart1)

    render(
      <CartProvider>
        <Probe />
      </CartProvider>,
    )

    await waitFor(() => expect(screen.getByTestId('count')).toHaveTextContent('2'))
  })

  it('calls addToCart and updates the count when add is invoked', async () => {
    mockAuthed()
    vi.spyOn(cartApi, 'getCart').mockResolvedValue(cart1)
    const addToCartSpy = vi.spyOn(cartApi, 'addToCart').mockResolvedValue(cart2)
    const user = userEvent.setup()

    render(
      <CartProvider>
        <Probe />
      </CartProvider>,
    )

    await waitFor(() => expect(screen.getByTestId('count')).toHaveTextContent('2'))

    await act(async () => {
      await user.click(screen.getByText('Add'))
    })

    expect(addToCartSpy).toHaveBeenCalledWith(1, 1)
    await waitFor(() => expect(screen.getByTestId('count')).toHaveTextContent('3'))
  })

  it('does not fetch the cart when logged out and itemCount is 0', async () => {
    vi.spyOn(authContext, 'useAuth').mockReturnValue({
      user: null,
      loading: false,
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
    })
    const getCartSpy = vi.spyOn(cartApi, 'getCart').mockResolvedValue(cart1)

    render(
      <CartProvider>
        <Probe />
      </CartProvider>,
    )

    expect(screen.getByTestId('count')).toHaveTextContent('0')
    // give any (unexpected) async mount effect a chance to run
    await Promise.resolve()
    expect(getCartSpy).not.toHaveBeenCalled()
  })
})
