// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { HomePage } from './HomePage'
import * as catalog from '../api/catalog'
import type { CollectionDto, PageResponse, ProductSummary } from '../api/catalog'
import * as content from '../api/content'
import type { ContentBlockDto, PublishedContent } from '../api/content'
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

function block(partial: Pick<ContentBlockDto, 'id' | 'blockKey' | 'type' | 'payload'>): ContentBlockDto {
  return { sortOrder: 0, active: true, updatedAt: '2024-01-01T00:00:00Z', ...partial }
}

const publishedContent: PublishedContent = {
  TRUST_STRIP: [
    block({
      id: 1, blockKey: 'home.trust_strip', type: 'TRUST_STRIP',
      payload: { items: [{ icon: 'verified', label: '100% Natural' }, { icon: 'local_shipping', label: 'Free Shipping' }] },
    }),
  ],
  TESTIMONIAL: [
    block({
      id: 2, blockKey: 'home.testimonial.1', type: 'TESTIMONIAL',
      payload: { author: 'Elara Vane', quote: 'Carrying a piece of the cosmos with me.', rating: 5 },
    }),
  ],
  FAQ: [
    block({
      id: 3, blockKey: 'home.faq.1', type: 'FAQ',
      payload: { question: 'Are the gems certified?', answer: 'Yes, every piece ships with certification.' },
    }),
  ],
}

function mockCatalog() {
  vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
  vi.spyOn(catalog, 'listProducts').mockResolvedValue({ content: [], page: 0, size: 4, totalElements: 0, totalPages: 0 })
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
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    expect(screen.getByText(/Avna Gems: Jewelry for the Divine Soul/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Explore Collections/i })).toHaveAttribute('href', '/shop')
    expect(screen.getByRole('link', { name: /Our Philosophy/i })).toHaveAttribute('href', '/philosophy')
  })

  it('renders a rail per collection type with product cards', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(collections)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText(/Shop by Stone/i)).toBeInTheDocument())
    expect(screen.getByText(/Shop by Purpose/i)).toBeInTheDocument()
    expect(screen.getAllByText('Rose Quartz Bracelet').length).toBeGreaterThan(0)
  })

  it('renders Sacred Curations bento tiles only for real collections, linked to their slugs', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(collections)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    const roseQuartzLinks = screen.getAllByRole('link', { name: /Rose Quartz/i })
    expect(roseQuartzLinks.some((l) => l.getAttribute('href') === '/collections/rose-quartz')).toBe(true)
    const loveLinks = screen.getAllByRole('link', { name: /Love/i })
    expect(loveLinks.some((l) => l.getAttribute('href') === '/collections/love')).toBe(true)
  })

  it('does not render Sacred Curations tiles when there are no collections', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryAllByRole('link', { name: /collections\// })).toHaveLength(0)
  })

  it('renders Blessing of the Month from a real best-selling product, linked to its PDP', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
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
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryByText(/Blessing of the Month/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/Shop by Stone/i)).not.toBeInTheDocument()
  })

  it('renders static Gems & Soul and newsletter sections', () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    expect(screen.getByText('Gems & Soul')).toBeInTheDocument()
    expect(screen.getByText('Join the Soul Circle')).toBeInTheDocument()
  })

  it('renders trust strip, testimonial, and FAQ sections from published content', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue(publishedContent)
    renderHome()
    await waitFor(() => expect(screen.getByText('100% Natural')).toBeInTheDocument())
    expect(screen.getByText('Free Shipping')).toBeInTheDocument()
    expect(screen.getByText(/Carrying a piece of the cosmos/i)).toBeInTheDocument()
    expect(screen.getByText('Elara Vane')).toBeInTheDocument()
    expect(screen.getByText('Are the gems certified?')).toBeInTheDocument()
    expect(screen.getByText(/every piece ships with certification/i)).toBeInTheDocument()
  })

  it('omits all content sections when the content request fails, without crashing', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockRejectedValue(new Error('boom'))
    renderHome()
    // The rest of the page still renders.
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.getByText('Join the Soul Circle')).toBeInTheDocument()
    expect(screen.queryByText('100% Natural')).not.toBeInTheDocument()
    expect(screen.queryByText('Elara Vane')).not.toBeInTheDocument()
    expect(screen.queryByText('Frequently Asked Questions')).not.toBeInTheDocument()
  })

  it('omits only the section whose type has no active blocks', async () => {
    mockCatalog()
    const { FAQ: _omitted, ...withoutFaq } = publishedContent
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue(withoutFaq)
    renderHome()
    await waitFor(() => expect(screen.getByText('100% Natural')).toBeInTheDocument())
    expect(screen.getByText('Elara Vane')).toBeInTheDocument()
    expect(screen.queryByText('Frequently Asked Questions')).not.toBeInTheDocument()
  })
})
