// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { OrderDetailPage } from './OrderDetailPage'
import * as ordersApi from '../api/orders'
import type { Order } from '../api/orders'
import { ApiClientError } from '../api/client'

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

function renderAt(id: string) {
  render(
    <MemoryRouter initialEntries={[`/orders/${id}`]}>
      <Routes>
        <Route path="/orders/:id" element={<OrderDetailPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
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
