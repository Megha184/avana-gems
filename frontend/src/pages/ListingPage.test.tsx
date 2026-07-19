// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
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

  it('shows the "Showing X of N" count', async () => {
    const spy = vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    render(
      <MemoryRouter initialEntries={['/shop']}>
        <Routes>
          <Route path="/shop" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(screen.getByText('Rose Quartz Bracelet')).toBeInTheDocument())
    expect(screen.getByText('Showing 1 of 1 pieces')).toBeInTheDocument()
    expect(spy).toHaveBeenCalled()
  })

  it('hides the in-stock checkbox on collection pages', async () => {
    vi.spyOn(catalog, 'getCollection').mockResolvedValue({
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
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
  })

  it('requests the next page when Next is clicked', async () => {
    const spy = vi.spyOn(catalog, 'listProducts').mockResolvedValue({
      ...page,
      totalPages: 2,
      page: 0,
    })
    render(
      <MemoryRouter initialEntries={['/shop']}>
        <Routes>
          <Route path="/shop" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(screen.getByText('Rose Quartz Bracelet')).toBeInTheDocument())

    fireEvent.click(screen.getByRole('button', { name: 'Next' }))

    await waitFor(() => {
      const lastCall = spy.mock.calls[spy.mock.calls.length - 1]
      expect(lastCall[0]).toMatchObject({ page: 1 })
    })
  })

  it('resets to page 0 when the sort changes', async () => {
    const spy = vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    render(
      <MemoryRouter initialEntries={['/shop?page=1']}>
        <Routes>
          <Route path="/shop" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(spy).toHaveBeenCalledWith(expect.objectContaining({ page: 1 })))

    fireEvent.change(screen.getByRole('combobox'), { target: { value: 'price_asc' } })

    await waitFor(() => {
      const lastCall = spy.mock.calls[spy.mock.calls.length - 1]
      expect(lastCall[0]).toMatchObject({ sort: 'price_asc', page: 0 })
    })
  })

  it('includes inStock when the checkbox is toggled', async () => {
    const spy = vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    render(
      <MemoryRouter initialEntries={['/shop']}>
        <Routes>
          <Route path="/shop" element={<ListingPage />} />
        </Routes>
      </MemoryRouter>,
    )
    await waitFor(() => expect(screen.getByText('Rose Quartz Bracelet')).toBeInTheDocument())

    fireEvent.click(screen.getByRole('checkbox'))

    await waitFor(() => {
      const lastCall = spy.mock.calls[spy.mock.calls.length - 1]
      expect(lastCall[0]).toMatchObject({ inStock: true })
    })
  })
})
