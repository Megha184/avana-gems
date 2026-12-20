// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { CheckoutPage } from './CheckoutPage'
import * as ordersApi from '../api/orders'
import type { Address, CheckoutQuote, Order } from '../api/orders'
import * as paymentsApi from '../api/payments'
import type { PaymentInit } from '../api/payments'
import { ApiClientError } from '../api/client'
import { CheckoutError } from '../lib/razorpay'
import * as authContext from '../auth/AuthContext'
import * as cartContext from '../cart/CartContext'

const navigateMock = vi.hoisted(() => vi.fn())
const openCheckoutMock = vi.hoisted(() => vi.fn())

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom')
  return { ...actual, useNavigate: () => navigateMock }
})

vi.mock('../lib/razorpay', async () => {
  const actual = await vi.importActual<typeof import('../lib/razorpay')>('../lib/razorpay')
  return { ...actual, openCheckout: openCheckoutMock }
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
    couponDiscount: 0,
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

const paymentInit: PaymentInit = {
  orderId: 77,
  razorpayOrderId: 'order_rzp_123',
  keyId: 'rzp_test_key',
  amountPaise: 103000,
  currency: 'INR',
}

const onlineOrder: Order = {
  ...placedOrder,
  id: 77,
  status: 'PENDING_PAYMENT',
  paymentMode: 'ONLINE',
  codFee: 0,
  total: 1030,
}

const refreshMock = vi.hoisted(() => vi.fn())

beforeEach(() => {
  refreshMock.mockClear()
  openCheckoutMock.mockReset()
  vi.spyOn(ordersApi, 'listAddresses').mockResolvedValue([address])
  vi.spyOn(ordersApi, 'getQuote').mockResolvedValue(quote)
  vi.spyOn(ordersApi, 'placeOrder').mockResolvedValue({ order: placedOrder })
  vi.spyOn(authContext, 'useAuth').mockReturnValue({
    user: { id: 1, name: 'Jane Doe', email: 'jane@example.com', role: 'CUSTOMER' },
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  })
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

  it('offers ONLINE as a selectable payment mode', async () => {
    renderPage()
    await waitFor(() =>
      expect(screen.getByRole('radio', { name: /online payment/i })).toBeInTheDocument(),
    )
    expect(screen.getByRole('radio', { name: /online payment/i })).toBeEnabled()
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

  describe('coupon', () => {
    it('applies a valid coupon, shows the discount line, and passes the code to placeOrder', async () => {
      const discountedQuote: CheckoutQuote = {
        items: [],
        breakdown: { ...quote.breakdown, couponDiscount: 100, total: 979 },
      }
      vi.spyOn(ordersApi, 'getQuote').mockImplementation((_mode, couponCode) =>
        Promise.resolve(couponCode ? discountedQuote : quote),
      )
      renderPage()
      await waitFor(() => expect(screen.getByText('₹1,079')).toBeInTheDocument())

      await userEvent.type(screen.getByLabelText(/coupon code/i), 'SOULSTAR10')
      await userEvent.click(screen.getByRole('button', { name: /^apply$/i }))

      await waitFor(() => expect(screen.getByText(/coupon \(soulstar10\)/i)).toBeInTheDocument())
      expect(screen.getByText('-₹100')).toBeInTheDocument()
      expect(screen.getByText('₹979')).toBeInTheDocument()

      await userEvent.click(screen.getByRole('radio', { name: /^Jane Doe/ }))
      await userEvent.click(screen.getByRole('button', { name: /place order/i }))

      await waitFor(() => expect(ordersApi.placeOrder).toHaveBeenCalledWith(5, 'COD', 'SOULSTAR10'))
    })

    it('shows an error for an invalid coupon and keeps the prior valid quote', async () => {
      vi.spyOn(ordersApi, 'getQuote').mockImplementation((_mode, couponCode) => {
        if (couponCode) {
          return Promise.reject(new ApiClientError('COUPON_INVALID', 'This coupon has expired.', 400))
        }
        return Promise.resolve(quote)
      })
      renderPage()
      await waitFor(() => expect(screen.getByText('₹1,079')).toBeInTheDocument())

      await userEvent.type(screen.getByLabelText(/coupon code/i), 'EXPIRED')
      await userEvent.click(screen.getByRole('button', { name: /^apply$/i }))

      await waitFor(() => expect(screen.getByText(/this coupon has expired/i)).toBeInTheDocument())
      // The prior valid quote stays visible — no crash, no discount line.
      expect(screen.getByText('₹1,079')).toBeInTheDocument()
      expect(screen.queryByText(/coupon \(expired\)/i)).not.toBeInTheDocument()
    })

    it('clears a stale coupon error and prompts when applying an empty field', async () => {
      const quoteSpy = vi.spyOn(ordersApi, 'getQuote').mockImplementation((_mode, couponCode) => {
        if (couponCode) {
          return Promise.reject(new ApiClientError('COUPON_INVALID', 'Invalid coupon code', 400))
        }
        return Promise.resolve(quote)
      })
      renderPage()
      await waitFor(() => expect(screen.getByText('₹1,079')).toBeInTheDocument())

      const input = screen.getByLabelText(/coupon code/i)
      await userEvent.type(input, 'BAD')
      await userEvent.click(screen.getByRole('button', { name: /^apply$/i }))
      await waitFor(() => expect(screen.getByText(/invalid coupon code/i)).toBeInTheDocument())

      const callsBefore = quoteSpy.mock.calls.length
      await userEvent.clear(input)
      expect(screen.queryByText(/invalid coupon code/i)).not.toBeInTheDocument()

      await userEvent.click(screen.getByRole('button', { name: /^apply$/i }))
      expect(screen.getByText(/please enter a coupon code/i)).toBeInTheDocument()
      expect(quoteSpy.mock.calls.length).toBe(callsBefore)
    })
  })

  describe('ONLINE payment flow', () => {
    async function selectOnlineMode() {
      renderPage()
      await waitFor(() => expect(screen.getByText('₹1,079')).toBeInTheDocument())
      await userEvent.click(screen.getByRole('radio', { name: /online payment/i }))
    }

    it('places the order, opens the Razorpay modal, verifies, and navigates', async () => {
      vi.spyOn(ordersApi, 'placeOrder').mockResolvedValue({ order: onlineOrder, payment: paymentInit })
      openCheckoutMock.mockResolvedValue({
        razorpayPaymentId: 'pay_abc',
        razorpayOrderId: 'order_rzp_123',
        razorpaySignature: 'sig_valid',
      })
      const verifySpy = vi.spyOn(paymentsApi, 'verifyPayment').mockResolvedValue({ status: 'verified' })

      await selectOnlineMode()
      await userEvent.click(screen.getByRole('button', { name: /pay now/i }))

      await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/orders/77?placed=1'))
      expect(ordersApi.placeOrder).toHaveBeenCalledWith(5, 'ONLINE')
      expect(openCheckoutMock).toHaveBeenCalledWith(
        expect.objectContaining({
          keyId: 'rzp_test_key',
          razorpayOrderId: 'order_rzp_123',
          amountPaise: 103000,
          currency: 'INR',
          prefill: {
            name: 'Jane Doe',
            email: 'jane@example.com',
            contact: '9999999999',
          },
        }),
      )
      expect(verifySpy).toHaveBeenCalledWith({
        razorpayOrderId: 'order_rzp_123',
        razorpayPaymentId: 'pay_abc',
        razorpaySignature: 'sig_valid',
      })
      expect(refreshMock).toHaveBeenCalled()
    })

    it('shows an error and keeps the order re-payable when the modal is dismissed', async () => {
      vi.spyOn(ordersApi, 'placeOrder').mockResolvedValue({ order: onlineOrder, payment: paymentInit })
      openCheckoutMock.mockRejectedValue(new CheckoutError('CHECKOUT_DISMISSED', 'Payment was cancelled.'))
      const verifySpy = vi.spyOn(paymentsApi, 'verifyPayment')

      await selectOnlineMode()
      await userEvent.click(screen.getByRole('button', { name: /pay now/i }))

      await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
      expect(screen.getByRole('alert')).toHaveTextContent(/payment was cancelled/i)
      expect(screen.getByRole('link', { name: /view your order/i })).toHaveAttribute('href', '/orders/77')
      expect(screen.getByRole('button', { name: /retry payment/i })).toBeEnabled()
      expect(screen.queryByRole('button', { name: /pay now/i })).not.toBeInTheDocument()
      expect(refreshMock).not.toHaveBeenCalled()
      expect(verifySpy).not.toHaveBeenCalled()
      expect(navigateMock).not.toHaveBeenCalled()
    })

    it('separates Razorpay error text from the saved-order sentence when missing punctuation', async () => {
      vi.spyOn(ordersApi, 'placeOrder').mockResolvedValue({ order: onlineOrder, payment: paymentInit })
      openCheckoutMock.mockRejectedValue(
        new CheckoutError('CHECKOUT_FAILED', 'Please contact our support team for help'),
      )

      await selectOnlineMode()
      await userEvent.click(screen.getByRole('button', { name: /pay now/i }))

      await waitFor(() =>
        expect(screen.getByRole('alert')).toHaveTextContent(
          'Please contact our support team for help. Your order is saved and awaiting payment.',
        ),
      )
    })

    it('retries with the same init fields after a failure, then verifies and navigates', async () => {
      vi.spyOn(ordersApi, 'placeOrder').mockResolvedValue({ order: onlineOrder, payment: paymentInit })
      openCheckoutMock
        .mockRejectedValueOnce(new CheckoutError('CHECKOUT_FAILED', 'Payment failed. Please try again.'))
        .mockResolvedValueOnce({
          razorpayPaymentId: 'pay_retry',
          razorpayOrderId: 'order_rzp_123',
          razorpaySignature: 'sig_valid',
        })
      const verifySpy = vi.spyOn(paymentsApi, 'verifyPayment').mockResolvedValue({ status: 'verified' })

      await selectOnlineMode()
      await userEvent.click(screen.getByRole('button', { name: /pay now/i }))
      await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())

      await userEvent.click(screen.getByRole('button', { name: /retry payment/i }))

      await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/orders/77?placed=1'))
      // A retry re-opens checkout — it never places a second order.
      expect(ordersApi.placeOrder).toHaveBeenCalledTimes(1)
      expect(openCheckoutMock).toHaveBeenCalledTimes(2)
      expect(openCheckoutMock).toHaveBeenLastCalledWith(
        expect.objectContaining({
          keyId: 'rzp_test_key',
          razorpayOrderId: 'order_rzp_123',
          amountPaise: 103000,
          currency: 'INR',
        }),
      )
      expect(verifySpy).toHaveBeenCalledWith({
        razorpayOrderId: 'order_rzp_123',
        razorpayPaymentId: 'pay_retry',
        razorpaySignature: 'sig_valid',
      })
    })

    it('surfaces PAYMENT_INIT_FAILED and leaves the user able to retry placing', async () => {
      vi.spyOn(ordersApi, 'placeOrder').mockRejectedValue(
        new ApiClientError('PAYMENT_INIT_FAILED', "Payment couldn't start. Please try again.", 502),
      )

      await selectOnlineMode()
      await userEvent.click(screen.getByRole('button', { name: /pay now/i }))

      await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
      expect(screen.getByRole('alert')).toHaveTextContent(/payment couldn't start/i)
      expect(openCheckoutMock).not.toHaveBeenCalled()
      expect(navigateMock).not.toHaveBeenCalled()
      expect(screen.getByRole('button', { name: /pay now/i })).toBeEnabled()
    })

    it('shows a non-final error when verification fails, without navigating', async () => {
      vi.spyOn(ordersApi, 'placeOrder').mockResolvedValue({ order: onlineOrder, payment: paymentInit })
      openCheckoutMock.mockResolvedValue({
        razorpayPaymentId: 'pay_abc',
        razorpayOrderId: 'order_rzp_123',
        razorpaySignature: 'sig_bad',
      })
      vi.spyOn(paymentsApi, 'verifyPayment').mockRejectedValue(
        new ApiClientError('PAYMENT_SIGNATURE_INVALID', 'Signature mismatch', 400),
      )

      await selectOnlineMode()
      await userEvent.click(screen.getByRole('button', { name: /pay now/i }))

      await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
      expect(screen.getByRole('alert')).toHaveTextContent(/couldn't confirm your payment yet/i)
      // The payment may have gone through — don't offer to pay again.
      expect(screen.queryByRole('button', { name: /retry payment/i })).not.toBeInTheDocument()
      expect(navigateMock).not.toHaveBeenCalled()
    })
  })

  describe('guest checkout', () => {
    it('allows a guest to place a COD order without signing in', async () => {
      const clearGuestCart = vi.fn()
      vi.spyOn(authContext, 'useAuth').mockReturnValue({
        user: null,
        loading: false,
        login: vi.fn(),
        register: vi.fn(),
        logout: vi.fn(),
      })
      vi.spyOn(cartContext, 'useCart').mockReturnValue({
        cart: { items: [{ variantId: 10, productName: 'Amethyst', productSlug: 'amethyst', variantLabel: 'Small', sku: 'AM-S', unitMrp: 1000, unitSellingPrice: 1000, qty: 1, stockQty: 5, lineTotal: 1000, inStock: true }], itemCount: 1, subtotal: 1000 },
        itemCount: 1,
        loading: false,
        refresh: refreshMock,
        add: vi.fn(),
        update: vi.fn(),
        remove: vi.fn(),
        clearGuestCart,
      })
      vi.spyOn(ordersApi, 'getGuestQuote').mockResolvedValue(quote)
      const placeGuestSpy = vi.spyOn(ordersApi, 'placeGuestOrder').mockResolvedValue({
        order: { ...placedOrder, id: 88 },
        guestToken: 'tok_abc123',
      })

      renderPage()
      await waitFor(() => expect(screen.getByText(/checking out as a guest/i)).toBeInTheDocument())
      await userEvent.type(screen.getByLabelText(/email address/i), 'guest@example.com')
      await userEvent.type(screen.getByLabelText(/full name/i), 'Guest Buyer')
      await userEvent.type(screen.getByLabelText(/address line 1/i), '10 MG Road')
      await userEvent.type(screen.getByLabelText(/^city/i), 'Pune')
      await userEvent.type(screen.getByLabelText(/^state/i), 'Maharashtra')
      await userEvent.type(screen.getByLabelText(/pincode/i), '411001')
      await userEvent.type(screen.getByLabelText(/phone/i), '9876543210')

      await userEvent.click(screen.getByRole('button', { name: /place order/i }))

      await waitFor(() =>
        expect(placeGuestSpy).toHaveBeenCalledWith(
          'guest@example.com',
          expect.objectContaining({ name: 'Guest Buyer', pincode: '411001', phone: '9876543210' }),
          [{ variantId: 10, qty: 1 }],
          'COD',
          undefined,
        ),
      )
      expect(clearGuestCart).toHaveBeenCalled()
      expect(navigateMock).toHaveBeenCalledWith('/guest/orders/88?token=tok_abc123&placed=1')
    })
  })
})
