// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ListingPage } from './ListingPage'
import * as catalog from '../api/catalog'
import type { PageResponse, ProductSummary } from '../api/catalog'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

const product: ProductSummary = {
  id: 1, name: 'Rose Quartz Bracelet', slug: 'rose-quartz-bracelet',
  imageUrl: 'rq.jpg', mrp: 1999, sellingPrice: 1499, discountPercent: 25,
  avgRating: 4.5, reviewCount: 12, sellingFast: true, soldOut: false,
}
const page: PageResponse<ProductSummary> = {
  content: [product], page: 0, size: 12, totalElements: 1, totalPages: 1,
}

describe('ListingPage', () => {
  it('renders products from listProducts on /shop', async () => {
    const spy = vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    render(
      <MemoryRouter initialEntries={['/shop']}>
        <Routes>
          <Route path="/shop" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(screen.getByText('Rose Quartz Bracelet')).toBeInTheDocument())
    expect(spy).toHaveBeenCalled()
  })

  it('uses getCollection and shows the collection name on /collections/:slug', async () => {
    const spy = vi.spyOn(catalog, 'getCollection').mockResolvedValue({
      collection: { id: 3, name: 'Love', slug: 'love', collectionType: 'PURPOSE', sortOrder: 1 },
      products: page,
    })
    render(
      <MemoryRouter initialEntries={['/collections/love']}>
        <Routes>
          <Route path="/collections/:slug" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Love' })).toBeInTheDocument())
    expect(spy).toHaveBeenCalledWith('love', expect.any(Object))
  })
})
