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

function renderHome() {
  return render(
    <AuthProvider>
      <MemoryRouter>
        <HomePage />
      </MemoryRouter>
    </AuthProvider>,
  )
}

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  localStorage.clear()
})

describe('HomePage', () => {
  it('renders the hero with headline and CTAs', () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
    vi.spyOn(catalog, 'listProducts').mockResolvedValue({ content: [], page: 0, size: 4, totalElements: 0, totalPages: 0 })
    renderHome()
    expect(screen.getByText(/Avna Gems: Jewelry for the Divine Soul/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Explore Collections/i })).toHaveAttribute('href', '/shop')
    expect(screen.getByRole('link', { name: /Our Philosophy/i })).toHaveAttribute('href', '/philosophy')
  })

  it('renders a rail per collection type with product cards', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(collections)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    renderHome()
    await waitFor(() => expect(screen.getByText(/Shop by Stone/i)).toBeInTheDocument())
    expect(screen.getByText(/Shop by Purpose/i)).toBeInTheDocument()
    expect(screen.getAllByText('Rose Quartz Bracelet').length).toBeGreaterThan(0)
  })

  it('renders Sacred Curations bento tiles only for real collections, linked to their slugs', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(collections)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    const roseQuartzLinks = screen.getAllByRole('link', { name: /Rose Quartz/i })
    expect(roseQuartzLinks.some((l) => l.getAttribute('href') === '/collections/rose-quartz')).toBe(true)
    const loveLinks = screen.getAllByRole('link', { name: /Love/i })
    expect(loveLinks.some((l) => l.getAttribute('href') === '/collections/love')).toBe(true)
  })

  it('does not render Sacred Curations tiles when there are no collections', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
    vi.spyOn(catalog, 'listProducts').mockResolvedValue({ content: [], page: 0, size: 4, totalElements: 0, totalPages: 0 })
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryAllByRole('link', { name: /collections\// })).toHaveLength(0)
  })

  it('renders Blessing of the Month from a real best-selling product, linked to its PDP', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    renderHome()
    await waitFor(() => expect(screen.getByText(/Blessing of the Month/i)).toBeInTheDocument())
    expect(screen.getAllByText('Rose Quartz Bracelet').length).toBeGreaterThan(0)
    expect(screen.getAllByText(/₹1,499/).length).toBeGreaterThan(0)
    expect(screen.getAllByText(/₹1,999/).length).toBeGreaterThan(0)
    const pdpLinks = screen.getAllByRole('link', { name: /Ritual/i })
    expect(pdpLinks.some((l) => l.getAttribute('href') === '/products/rose-quartz-bracelet')).toBe(true)
  })

  it('leaves rails and blessing empty when the fetches fail', async () => {
    vi.spyOn(catalog, 'listCollections').mockRejectedValue(new Error('boom'))
    vi.spyOn(catalog, 'listProducts').mockRejectedValue(new Error('boom'))
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryByText(/Blessing of the Month/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/Shop by Stone/i)).not.toBeInTheDocument()
  })

  it('renders static Gems & Soul, Soulstars, and newsletter sections', () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
    vi.spyOn(catalog, 'listProducts').mockResolvedValue({ content: [], page: 0, size: 4, totalElements: 0, totalPages: 0 })
    renderHome()
    expect(screen.getByText('Gems & Soul')).toBeInTheDocument()
    expect(screen.getByText('Join the Soul Circle')).toBeInTheDocument()
  })
})
