// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CheckoutPage } from './CheckoutPage'
import * as ordersApi from '../api/orders'
import type { Address, CheckoutQuote, Order } from '../api/orders'
import * as cartContext from '../cart/CartContext'

const navigateMock = vi.hoisted(() => vi.fn())

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom')
  return { ...actual, useNavigate: () => navigateMock }
})

const address: Address = {
  id: 5,
  name: 'Jane Doe',
  line1: '221B Baker St',
  line2: null,
  city: 'Mumbai',
  state: 'MH',
  pincode: '400001',
  phone: '9999999999',
  isDefault: true,
}

const quote: CheckoutQuote = {
  items: [],
  breakdown: {
    subtotal: 1000,
    gstAmount: 30,
    codFee: 49,
    prepaidDiscount: 0,
    total: 1079,
    codAllowed: true,
  },
}

const placedOrder: Order = {
  id: 42,
  status: 'PLACED',
  paymentMode: 'COD',
  subtotal: 1000,
  gstAmount: 30,
  codFee: 49,
  prepaidDiscount: 0,
  total: 1079,
  shipTo: {
    name: 'Jane Doe',
    line1: '221B Baker St',
    line2: null,
    city: 'Mumbai',
    state: 'MH',
    pincode: '400001',
    phone: '9999999999',
  },
  items: [],
  createdAt: '2026-07-18T00:00:00Z',
}

const refreshMock = vi.hoisted(() => vi.fn())

beforeEach(() => {
  refreshMock.mockClear()
  vi.spyOn(ordersApi, 'listAddresses').mockResolvedValue([address])
  vi.spyOn(ordersApi, 'getQuote').mockResolvedValue(quote)
  vi.spyOn(ordersApi, 'placeOrder').mockResolvedValue(placedOrder)
  vi.spyOn(cartContext, 'useCart').mockReturnValue({
    cart: { items: [{ variantId: 10, productName: 'Amethyst', productSlug: 'amethyst', variantLabel: 'Small', sku: 'AM-S', unitMrp: 1000, unitSellingPrice: 1000, qty: 1, stockQty: 5, lineTotal: 1000, inStock: true }], itemCount: 1, subtotal: 1000 },
    itemCount: 1,
    loading: false,
    refresh: refreshMock,
    add: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
  })
})

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  navigateMock.mockClear()
})

function renderPage() {
  render(
    <MemoryRouter initialEntries={['/checkout']}>
      <CheckoutPage />
    </MemoryRouter>,
  )
}

describe('CheckoutPage', () => {
  it('renders the COD price summary with fee and total', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText('₹49')).toBeInTheDocument())
    expect(screen.getByText('₹1,079')).toBeInTheDocument()
  })

  it('shows ONLINE as disabled', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByLabelText(/online/i)).toBeInTheDocument())
    expect(screen.getByLabelText(/online/i)).toBeDisabled()
  })

  it('places a COD order and navigates to the order page', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText('₹1,079')).toBeInTheDocument())

    await userEvent.click(screen.getByRole('radio', { name: /^Jane Doe/ }))
    await userEvent.click(screen.getByRole('button', { name: /place order/i }))

    await waitFor(() => expect(ordersApi.placeOrder).toHaveBeenCalledWith(5, 'COD'))
    expect(navigateMock).toHaveBeenCalledWith('/orders/42?placed=1')
  })

  it('refreshes the cart after placing an order', async () => {
    renderPage()
    await waitFor(() => expect(screen.getByText('₹1,079')).toBeInTheDocument())

    await userEvent.click(screen.getByRole('radio', { name: /^Jane Doe/ }))
    await userEvent.click(screen.getByRole('button', { name: /place order/i }))

    await waitFor(() => expect(refreshMock).toHaveBeenCalled())
  })

  it('disables placing a COD order and shows a note when the quote disallows COD', async () => {
    vi.spyOn(ordersApi, 'getQuote').mockResolvedValue({
      ...quote,
      breakdown: { ...quote.breakdown, codAllowed: false },
    })
    renderPage()

    await waitFor(() =>
      expect(screen.getByText(/cash on delivery isn't available/i)).toBeInTheDocument(),
    )
    expect(screen.getByRole('button', { name: /place order/i })).toBeDisabled()
  })
})
