// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { OrderDetailPage } from './OrderDetailPage'
import * as ordersApi from '../api/orders'
import type { Order } from '../api/orders'
import * as paymentsApi from '../api/payments'
import { ApiClientError } from '../api/client'
import * as authContext from '../auth/AuthContext'
import * as cartContext from '../cart/CartContext'
import * as razorpayLib from '../lib/razorpay'

const order: Order = {
  id: 42,
  status: 'PAID',
  paymentMode: 'ONLINE',
  subtotal: 1000,
  gstAmount: 30,
  codFee: 0,
  prepaidDiscount: 0,
  total: 1000,
  shipTo: {
    name: 'Jane Doe',
    line1: '221B Baker St',
    line2: null,
    city: 'Mumbai',
    state: 'MH',
    pincode: '400001',
    phone: '9999999999',
  },
  items: [
    {
      productName: 'Amethyst',
      variantLabel: 'Small',
      sku: 'AM-S',
      qty: 1,
      unitMrp: 1000,
      unitSellingPrice: 1000,
      lineTotal: 1000,
    },
  ],
  createdAt: '2026-07-18T00:00:00Z',
}

function renderAt(id: string, query = '') {
  render(
    <MemoryRouter initialEntries={[`/orders/${id}${query}`]}>
      <Routes>
        <Route path="/orders/:id" element={<OrderDetailPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.spyOn(authContext, 'useAuth').mockReturnValue({
    user: { id: 1, name: 'Jane Doe', email: 'jane@example.com', role: 'CUSTOMER' },
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  })
  vi.spyOn(cartContext, 'useCart').mockReturnValue({
    cart: null,
    itemCount: 0,
    loading: false,
    refresh: vi.fn(),
    add: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
  })
  vi.stubGlobal('URL', {
    ...URL,
    createObjectURL: vi.fn().mockReturnValue('blob:mock-url'),
    revokeObjectURL: vi.fn(),
  })
})

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('OrderDetailPage order-placed banner', () => {
  it('shows the COD-confirmed message for a just-placed COD order', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue({
      ...order,
      paymentMode: 'COD',
      status: 'COD_CONFIRMED',
    })

    renderAt('42', '?placed=1')
    await waitFor(() => expect(screen.getByRole('heading', { name: /order #42/i })).toBeInTheDocument())

    expect(screen.getByText(/your cod order is confirmed/i)).toBeInTheDocument()
  })

  it('shows a payment-pending message (not "confirmed") for a just-placed ONLINE order awaiting payment', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue({
      ...order,
      paymentMode: 'ONLINE',
      status: 'PENDING_PAYMENT',
    })

    renderAt('42', '?placed=1')
    await waitFor(() => expect(screen.getByRole('heading', { name: /order #42/i })).toBeInTheDocument())

    expect(screen.getByText(/we'll confirm your payment shortly/i)).toBeInTheDocument()
    expect(screen.queryByText(/confirmed/i)).not.toBeInTheDocument()
  })

  it('shows a payment-confirmed message for a just-placed ONLINE order that is already PAID', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue({
      ...order,
      paymentMode: 'ONLINE',
      status: 'PAID',
    })

    renderAt('42', '?placed=1')
    await waitFor(() => expect(screen.getByRole('heading', { name: /order #42/i })).toBeInTheDocument())

    expect(screen.getByText(/your payment is confirmed/i)).toBeInTheDocument()
  })

  it('does not show any banner when the order was not just placed', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue(order)

    renderAt('42')
    await waitFor(() => expect(screen.getByRole('heading', { name: /order #42/i })).toBeInTheDocument())

    expect(screen.queryByText(/thank you/i)).not.toBeInTheDocument()
  })
})

describe('OrderDetailPage invoice download', () => {
  it('renders the download button for an invoiceable order and triggers the download', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue(order)
    const blob = new Blob(['%PDF-1.4'], { type: 'application/pdf' })
    const downloadSpy = vi.spyOn(ordersApi, 'downloadInvoice').mockResolvedValue(blob)
    const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})

    renderAt('42')
    await waitFor(() => expect(screen.getByRole('heading', { name: /order #42/i })).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /download invoice/i }))

    await waitFor(() => expect(downloadSpy).toHaveBeenCalledWith(42))
    expect(URL.createObjectURL).toHaveBeenCalledWith(blob)
    expect(clickSpy).toHaveBeenCalled()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:mock-url')
  })

  it('does not render the download button for a non-invoiceable order', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue({ ...order, status: 'PENDING_PAYMENT' })
    renderAt('42')
    await waitFor(() => expect(screen.getByRole('heading', { name: /order #42/i })).toBeInTheDocument())
    expect(screen.queryByRole('button', { name: /download invoice/i })).not.toBeInTheDocument()
  })

  it('shows an inline error and does not crash when the download fails', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue(order)
    vi.spyOn(ordersApi, 'downloadInvoice').mockRejectedValue(
      new ApiClientError('INVOICE_NOT_AVAILABLE', 'Invoice is available once the order is confirmed', 409),
    )

    renderAt('42')
    await waitFor(() => expect(screen.getByRole('heading', { name: /order #42/i })).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /download invoice/i }))

    await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
    expect(screen.getByRole('alert')).toHaveTextContent(/invoice is available once the order is confirmed/i)
  })
})

describe('OrderDetailPage discounts and payment retry', () => {
  it('shows friendly status, prepaid discount, and coupon discount in price breakdown', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue({
      ...order,
      status: 'PAYMENT_FAILED',
      subtotal: 1000,
      couponCode: 'SAVE100',
      couponDiscount: 100,
      prepaidDiscount: 45,
      codFee: 0,
      total: 855,
    })

    renderAt('42')
    await waitFor(() => expect(screen.getByText(/status: payment failed/i)).toBeInTheDocument())
    expect(screen.getByText(/coupon \(save100\)/i)).toBeInTheDocument()
    expect(screen.getByText('-₹100')).toBeInTheDocument()
    expect(screen.getByText('-₹45')).toBeInTheDocument()
    expect(screen.getByText('₹855')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /shop again/i })).toHaveAttribute('href', '/shop')
  })

  it('retries payment on a PENDING_PAYMENT order with Razorpay prefill', async () => {
    vi.spyOn(ordersApi, 'getOrder').mockResolvedValue({
      ...order,
      status: 'PENDING_PAYMENT',
    })
    const initSpy = vi.spyOn(paymentsApi, 'getOrderPaymentInit').mockResolvedValue({
      orderId: 42,
      razorpayOrderId: 'order_rzp_retry',
      keyId: 'rzp_test_key',
      amountPaise: 100000,
      currency: 'INR',
    })
    const openSpy = vi.spyOn(razorpayLib, 'openCheckout').mockResolvedValue({
      razorpayOrderId: 'order_rzp_retry',
      razorpayPaymentId: 'pay_retry',
      razorpaySignature: 'sig_retry',
    })
    const verifySpy = vi.spyOn(paymentsApi, 'verifyPayment').mockResolvedValue({ status: 'PENDING_PAYMENT' })

    renderAt('42')
    await waitFor(() => expect(screen.getByRole('button', { name: /retry payment/i })).toBeInTheDocument())
    await userEvent.click(screen.getByRole('button', { name: /retry payment/i }))

    await waitFor(() => expect(initSpy).toHaveBeenCalledWith(42))
    expect(openSpy).toHaveBeenCalledWith(
      expect.objectContaining({
        razorpayOrderId: 'order_rzp_retry',
        prefill: { name: 'Jane Doe', email: 'jane@example.com', contact: '9999999999' },
      }),
    )
    expect(verifySpy).toHaveBeenCalledWith({
      razorpayOrderId: 'order_rzp_retry',
      razorpayPaymentId: 'pay_retry',
      razorpaySignature: 'sig_retry',
    })
  })

  it('loads a guest order via query token and downloads invoice using the guest endpoint', async () => {
    const guestOrderSpy = vi.spyOn(ordersApi, 'getGuestOrder').mockResolvedValue(order)
    const guestInvoiceSpy = vi
      .spyOn(ordersApi, 'downloadGuestInvoice')
      .mockResolvedValue(new Blob(['%PDF-1.4'], { type: 'application/pdf' }))
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})

    render(
      <MemoryRouter initialEntries={['/guest/orders/42?token=tok_xyz&placed=1']}>
        <Routes>
          <Route path="/guest/orders/:id" element={<OrderDetailPage guest />} />
        </Routes>
      </MemoryRouter>,
    )

    await waitFor(() => expect(guestOrderSpy).toHaveBeenCalledWith(42, 'tok_xyz'))
    expect(screen.getByText(/bookmark this link/i)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: /download invoice/i }))
    await waitFor(() => expect(guestInvoiceSpy).toHaveBeenCalledWith(42, 'tok_xyz'))
  })
})
