// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { HomePage } from './HomePage'
import * as catalog from '../api/catalog'
import type { CollectionDto, PageResponse, ProductSummary } from '../api/catalog'
import { AuthProvider } from '../auth/AuthContext'

const collections: CollectionDto[] = [
  { id: 1, name: 'Rose Quartz', slug: 'rose-quartz', collectionType: 'STONE', sortOrder: 1 },
  { id: 2, name: 'Love', slug: 'love', collectionType: 'PURPOSE', sortOrder: 1 },
]
const product: ProductSummary = {
  id: 1, name: 'Rose Quartz Bracelet', slug: 'rose-quartz-bracelet',
  imageUrl: 'rq.jpg', mrp: 1999, sellingPrice: 1499, discountPercent: 25,
  avgRating: 4.5, reviewCount: 12, sellingFast: true, soldOut: false,
}
const page: PageResponse<ProductSummary> = {
  content: [product], page: 0, size: 4, totalElements: 1, totalPages: 1,
}

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  localStorage.clear()
})

describe('HomePage', () => {
  it('renders a rail per collection type with product cards', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(collections)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    render(
      <AuthProvider>
        <MemoryRouter>
          <HomePage />
        </MemoryRouter>
      </AuthProvider>,
    )
    await waitFor(() => expect(screen.getByText(/Shop by Stone/i)).toBeInTheDocument())
    expect(screen.getByText(/Shop by Purpose/i)).toBeInTheDocument()
    expect(screen.getAllByText('Rose Quartz Bracelet').length).toBeGreaterThan(0)
  })
})
