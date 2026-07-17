// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ProductPage } from './ProductPage'
import * as catalog from '../api/catalog'
import type { ProductDetail } from '../api/catalog'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

const detail: ProductDetail = {
  id: 1, name: 'Amethyst Cluster', slug: 'amethyst-cluster',
  description: 'Raw amethyst.', certificationLabel: 'Lab Certified',
  avgRating: 4.2, reviewCount: 8, sellingFast: false, soldOut: false,
  images: [{ url: 'a.jpg', sortOrder: 0 }, { url: 'b.jpg', sortOrder: 1 }],
  variants: [
    { id: 10, label: 'Small', mrp: 1000, sellingPrice: 800, discountPercent: 20, stockQty: 4, sku: 'AM-S', soldOut: false },
    { id: 11, label: 'Large', mrp: 2000, sellingPrice: 1800, discountPercent: 10, stockQty: 0, sku: 'AM-L', soldOut: true },
  ],
  collections: [], related: [],
}

function renderAt(slug: string) {
  render(
    <MemoryRouter initialEntries={[`/products/${slug}`]}>
      <Routes>
        <Route path="/products/:slug" element={<ProductPage />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('ProductPage', () => {
  it('shows the first variant price and switches on selection', async () => {
    vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByText('Amethyst Cluster')).toBeInTheDocument())
    expect(screen.getByText('₹800')).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText(/variant/i), 'AM-L')
    expect(screen.getByText('₹1,800')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /add to cart/i })).toBeDisabled()
  })

  it('renders not-found on 404', async () => {
    vi.spyOn(catalog, 'getProduct').mockRejectedValue(
      Object.assign(new Error('nope'), { status: 404 }),
    )
    renderAt('ghost')
    await waitFor(() => expect(screen.getByText(/not found/i)).toBeInTheDocument())
  })
})
