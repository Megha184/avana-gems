// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { OrdersPage } from './OrdersPage'
import * as ordersApi from '../api/orders'
import type { OrderSummary } from '../api/orders'

const summaries: OrderSummary[] = [
  {
    id: 101,
    status: 'PLACED',
    paymentMode: 'COD',
    total: 1079,
    itemCount: 2,
    createdAt: '2026-07-18T00:00:00Z',
  },
  {
    id: 102,
    status: 'DELIVERED',
    paymentMode: 'COD',
    total: 2499,
    itemCount: 1,
    createdAt: '2026-07-10T00:00:00Z',
  },
]

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

function renderPage() {
  render(
    <MemoryRouter>
      <OrdersPage />
    </MemoryRouter>,
  )
}

describe('OrdersPage', () => {
  it('renders order summaries with totals and links to detail pages', async () => {
    vi.spyOn(ordersApi, 'listOrders').mockResolvedValue(summaries)
    renderPage()

    expect(await screen.findByText('₹1,079')).toBeInTheDocument()
    expect(screen.getByText('₹2,499')).toBeInTheDocument()

    const link101 = screen.getByRole('link', { name: /101/ })
    expect(link101).toHaveAttribute('href', '/orders/101')
    const link102 = screen.getByRole('link', { name: /102/ })
    expect(link102).toHaveAttribute('href', '/orders/102')
  })

  it('shows an empty-state message when there are no orders', async () => {
    vi.spyOn(ordersApi, 'listOrders').mockResolvedValue([])
    renderPage()

    expect(await screen.findByText(/no orders yet/i)).toBeInTheDocument()
  })

  it('shows an error message when listOrders rejects', async () => {
    vi.spyOn(ordersApi, 'listOrders').mockRejectedValue(new Error('boom'))
    renderPage()

    expect(await screen.findByText(/something went wrong loading your orders/i)).toBeInTheDocument()
  })
})
