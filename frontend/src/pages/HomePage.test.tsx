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
import * as blog from '../api/blog'
import type { BlogPostSummary } from '../api/blog'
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

// The decluttered homepage only consumes the TESTIMONIAL block. TRUST_STRIP and FAQ
// blocks may still be published but are intentionally not rendered on the home page.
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

const founderContent: PublishedContent = {
  RICH_TEXT: [
    block({
      id: 4, blockKey: 'home.founder', type: 'RICH_TEXT',
      payload: { html: '<p>Founded by a lifelong gem seeker on a mission of intention.</p>' },
    }),
  ],
}

// listProducts serves both the best-seller (rating) and What's New (newest) rails.
// Route by the requested sort so each rail can be asserted independently.
function mockProductsBySort(bySort: Partial<Record<string, PageResponse<ProductSummary>>>) {
  const empty: PageResponse<ProductSummary> = { content: [], page: 0, size: 8, totalElements: 0, totalPages: 0 }
  vi.spyOn(catalog, 'listProducts').mockImplementation((params?: catalog.ProductListParams) =>
    Promise.resolve(bySort[params?.sort ?? ''] ?? empty),
  )
}

function mockCatalog() {
  vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
  vi.spyOn(catalog, 'listProducts').mockResolvedValue({ content: [], page: 0, size: 4, totalElements: 0, totalPages: 0 })
  vi.spyOn(blog, 'listBlogPosts').mockResolvedValue({ content: [], page: 0, size: 3, totalElements: 0, totalPages: 0 })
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
    expect(screen.getByText(/Avana Gems: Jewellery for the Divine Soul/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Explore Collections/i })).toHaveAttribute('href', '/shop')
    expect(screen.getByRole('link', { name: /Our Philosophy/i })).toHaveAttribute('href', '/philosophy')
  })

  it('does not render Shop-by product rails (decluttered to match design)', async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(collections)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue(page)
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryByText(/Shop by Stone/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/Shop by Purpose/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/Shop by Zodiac/i)).not.toBeInTheDocument()
  })

  it('renders Sacred Curations tiles only for real collections, linked to their slugs', async () => {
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

  it('renders at most four Sacred Curations tiles', async () => {
    const many: CollectionDto[] = Array.from({ length: 7 }, (_, i) => ({
      id: i + 1, name: `Collection ${i + 1}`, slug: `collection-${i + 1}`,
      collectionType: 'STONE', sortOrder: i,
    }))
    vi.spyOn(catalog, 'listCollections').mockResolvedValue(many)
    vi.spyOn(catalog, 'listProducts').mockResolvedValue({ content: [], page: 0, size: 4, totalElements: 0, totalPages: 0 })
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    const tileLinks = screen.getAllByRole('link').filter((l) => (l.getAttribute('href') ?? '').startsWith('/collections/'))
    expect(tileLinks).toHaveLength(4)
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

  it('leaves curations and blessing empty when the fetches fail', async () => {
    vi.spyOn(catalog, 'listCollections').mockRejectedValue(new Error('boom'))
    vi.spyOn(catalog, 'listProducts').mockRejectedValue(new Error('boom'))
    vi.spyOn(blog, 'listBlogPosts').mockRejectedValue(new Error('boom'))
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryByText(/Blessing of the Month/i)).not.toBeInTheDocument()
    expect(screen.queryAllByRole('link', { name: /collections\// })).toHaveLength(0)
  })

  it('renders Gems & Soul from fetched blog posts, and the newsletter section', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    const posts: BlogPostSummary[] = [
      {
        id: 1, slug: 'understanding-amethyst', title: 'Understanding Amethyst', category: 'MINDFULNESS',
        excerpt: 'Dive into the calming resonance of the stone of spirit...',
        coverImageUrl: null, publishedAt: '2024-01-01T00:00:00Z',
      },
    ]
    vi.spyOn(blog, 'listBlogPosts').mockResolvedValue({ content: posts, page: 0, size: 3, totalElements: 1, totalPages: 1 })
    renderHome()
    await waitFor(() => expect(screen.getByText('Gems & Soul')).toBeInTheDocument())
    expect(screen.getByText('Understanding Amethyst')).toBeInTheDocument()
    expect(screen.getByText('Join the Soul Circle')).toBeInTheDocument()
  })

  it('omits Gems & Soul when there are no blog posts', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    vi.spyOn(blog, 'listBlogPosts').mockResolvedValue({ content: [], page: 0, size: 3, totalElements: 0, totalPages: 0 })
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryByText('Gems & Soul')).not.toBeInTheDocument()
  })

  it('renders the testimonial but not the removed trust strip or FAQ sections', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue(publishedContent)
    renderHome()
    await waitFor(() => expect(screen.getByText('Elara Vane')).toBeInTheDocument())
    expect(screen.getByText(/Carrying a piece of the cosmos/i)).toBeInTheDocument()
    // Trust strip and FAQ are intentionally not on the decluttered home page.
    expect(screen.queryByText('100% Natural')).not.toBeInTheDocument()
    expect(screen.queryByText('Free Shipping')).not.toBeInTheDocument()
    expect(screen.queryByText('Are the gems certified?')).not.toBeInTheDocument()
    expect(screen.queryByText('Frequently Asked Questions')).not.toBeInTheDocument()
  })

  it('omits the testimonial when the content request fails, without crashing', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockRejectedValue(new Error('boom'))
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.getByText('Join the Soul Circle')).toBeInTheDocument()
    expect(screen.queryByText('Elara Vane')).not.toBeInTheDocument()
  })

  it("renders What's New from newest-sorted products, each linked to its PDP with prices", async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
    mockProductsBySort({ newest: { content: [product], page: 0, size: 8, totalElements: 1, totalPages: 1 } })
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText("What's New")).toBeInTheDocument())
    const links = screen.getAllByRole('link', { name: /Rose Quartz Bracelet/i })
    expect(links.some((l) => l.getAttribute('href') === '/products/rose-quartz-bracelet')).toBe(true)
    expect(screen.getAllByText(/₹1,499/).length).toBeGreaterThan(0)
    expect(screen.getAllByText(/₹1,999/).length).toBeGreaterThan(0)
  })

  it("omits What's New entirely when the newest fetch fails", async () => {
    vi.spyOn(catalog, 'listCollections').mockResolvedValue([])
    vi.spyOn(catalog, 'listProducts').mockImplementation((params?: catalog.ProductListParams) =>
      params?.sort === 'newest'
        ? Promise.reject(new Error('boom'))
        : Promise.resolve({ content: [], page: 0, size: 4, totalElements: 0, totalPages: 0 }),
    )
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryByText("What's New")).not.toBeInTheDocument()
  })

  it("omits What's New until data resolves and when there are no newest products", async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    // No skeleton/loading placeholder before data resolves.
    expect(screen.queryByText("What's New")).not.toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('Sacred Curations')).toBeInTheDocument())
    expect(screen.queryByText("What's New")).not.toBeInTheDocument()
  })

  it('renders the Meet the Founder RICH_TEXT block when published', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue(founderContent)
    renderHome()
    await waitFor(() => expect(screen.getByText('Meet the Founder')).toBeInTheDocument())
    expect(screen.getByText(/lifelong gem seeker on a mission of intention/i)).toBeInTheDocument()
    const cta = screen.getByRole('link', { name: /Learn Her Story/i })
    expect(cta).toHaveAttribute('href', '/journey')
    expect(screen.queryByText('Meet the Curator')).not.toBeInTheDocument()
  })

  it('renders the static Meet the Founder fallback when the block is absent', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockResolvedValue({})
    renderHome()
    await waitFor(() => expect(screen.getByText('Meet the Founder')).toBeInTheDocument())
    expect(screen.getByRole('link', { name: /Learn Her Story/i })).toHaveAttribute('href', '/journey')
    expect(screen.queryByText('Meet the Curator')).not.toBeInTheDocument()
  })

  it('renders the static Meet the Founder fallback without crashing when content fetch fails', async () => {
    mockCatalog()
    vi.spyOn(content, 'getPublishedContent').mockRejectedValue(new Error('boom'))
    renderHome()
    await waitFor(() => expect(screen.getByText('Meet the Founder')).toBeInTheDocument())
    expect(screen.getByRole('link', { name: /Learn Her Story/i })).toHaveAttribute('href', '/journey')
  })
})
