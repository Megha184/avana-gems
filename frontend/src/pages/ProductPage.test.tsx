// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ProductPage } from './ProductPage'
import * as catalog from '../api/catalog'
import type { ProductDetail } from '../api/catalog'
import * as reviewsApi from '../api/reviews'
import type { ReviewDto, ReviewableItemDto } from '../api/reviews'
import * as cartContext from '../cart/CartContext'
import * as authContext from '../auth/AuthContext'

const navigateMock = vi.hoisted(() => vi.fn())

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom')
  return { ...actual, useNavigate: () => navigateMock }
})

beforeEach(() => {
  vi.spyOn(cartContext, 'useCart').mockReturnValue({
    cart: null, itemCount: 0, loading: false, refresh: vi.fn(), add: vi.fn().mockResolvedValue(true),
    update: vi.fn(), remove: vi.fn(),
  })
  vi.spyOn(authContext, 'useAuth').mockReturnValue({
    user: { id: 1, name: 'Jane', email: 'jane@example.com', role: 'CUSTOMER' },
    loading: false, login: vi.fn(), register: vi.fn(), logout: vi.fn(),
  })
  vi.spyOn(reviewsApi, 'listProductReviews').mockResolvedValue([])
  vi.spyOn(reviewsApi, 'listReviewable').mockResolvedValue([])
})

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  navigateMock.mockClear()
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
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())
    expect(screen.getByText('₹800')).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText(/variant/i), 'AM-L')
    expect(screen.getByText('₹1,800')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /add to cart/i })).toBeDisabled()
  })

  it('hides the variant selector when there is only one variant', async () => {
    vi.spyOn(catalog, 'getProduct').mockResolvedValue({
      ...detail,
      variants: [detail.variants[0]],
    })
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())
    expect(screen.queryByLabelText(/variant/i)).not.toBeInTheDocument()
  })

  it('renders not-found on 404', async () => {
    vi.spyOn(catalog, 'getProduct').mockRejectedValue(
      Object.assign(new Error('nope'), { status: 404 }),
    )
    renderAt('ghost')
    await waitFor(() => expect(screen.getByText(/not found/i)).toBeInTheDocument())
  })

  it('adds the selected variant to the cart when logged in', async () => {
    const add = vi.fn().mockResolvedValue(true)
    vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
    vi.spyOn(cartContext, 'useCart').mockReturnValue({
      cart: null, itemCount: 0, loading: false, refresh: vi.fn(), add,
      update: vi.fn(), remove: vi.fn(),
    })
    vi.spyOn(authContext, 'useAuth').mockReturnValue({
      user: { id: 1, name: 'Jane', email: 'jane@example.com', role: 'CUSTOMER' },
      loading: false, login: vi.fn(), register: vi.fn(), logout: vi.fn(),
    })
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /add to cart/i }))
    expect(add).toHaveBeenCalledWith(10, 1)
    expect(screen.getByRole('status')).toHaveTextContent(/added to your cart/i)
    expect(navigateMock).not.toHaveBeenCalled()
  })

  it('adds to cart then navigates to checkout on Buy Now', async () => {
    const add = vi.fn().mockResolvedValue(true)
    vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
    vi.spyOn(cartContext, 'useCart').mockReturnValue({
      cart: null, itemCount: 0, loading: false, refresh: vi.fn(), add,
      update: vi.fn(), remove: vi.fn(),
    })
    vi.spyOn(authContext, 'useAuth').mockReturnValue({
      user: { id: 1, name: 'Jane', email: 'jane@example.com', role: 'CUSTOMER' },
      loading: false, login: vi.fn(), register: vi.fn(), logout: vi.fn(),
    })
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /buy now/i }))
    expect(add).toHaveBeenCalledWith(10, 1)
    expect(navigateMock).toHaveBeenCalledWith('/checkout')
  })

  it('shows an inline error and does not navigate when add to cart fails', async () => {
    const add = vi.fn().mockResolvedValue(false)
    vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
    vi.spyOn(cartContext, 'useCart').mockReturnValue({
      cart: null, itemCount: 0, loading: false, refresh: vi.fn(), add,
      update: vi.fn(), remove: vi.fn(),
    })
    vi.spyOn(authContext, 'useAuth').mockReturnValue({
      user: { id: 1, name: 'Jane', email: 'jane@example.com', role: 'CUSTOMER' },
      loading: false, login: vi.fn(), register: vi.fn(), logout: vi.fn(),
    })
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /add to cart/i }))

    expect(add).toHaveBeenCalledWith(10, 1)
    await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
    expect(screen.getByRole('alert')).toHaveTextContent(/could not add this item to your cart/i)
    expect(navigateMock).not.toHaveBeenCalled()
  })

  it('shows an inline error and does not navigate when buy now fails to add', async () => {
    const add = vi.fn().mockResolvedValue(false)
    vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
    vi.spyOn(cartContext, 'useCart').mockReturnValue({
      cart: null, itemCount: 0, loading: false, refresh: vi.fn(), add,
      update: vi.fn(), remove: vi.fn(),
    })
    vi.spyOn(authContext, 'useAuth').mockReturnValue({
      user: { id: 1, name: 'Jane', email: 'jane@example.com', role: 'CUSTOMER' },
      loading: false, login: vi.fn(), register: vi.fn(), logout: vi.fn(),
    })
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /buy now/i }))

    expect(add).toHaveBeenCalledWith(10, 1)
    await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
    expect(navigateMock).not.toHaveBeenCalled()
  })

  it('adds to guest cart when logged out instead of redirecting to login', async () => {
    const add = vi.fn().mockResolvedValue(true)
    vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
    vi.spyOn(cartContext, 'useCart').mockReturnValue({
      cart: null, itemCount: 0, loading: false, refresh: vi.fn(), add,
      update: vi.fn(), remove: vi.fn(),
    })
    vi.spyOn(authContext, 'useAuth').mockReturnValue({
      user: null, loading: false, login: vi.fn(), register: vi.fn(), logout: vi.fn(),
    })
    renderAt('amethyst-cluster')
    await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /add to cart/i }))
    expect(add).toHaveBeenCalledWith(
      10,
      1,
      expect.objectContaining({ productSlug: 'amethyst-cluster', sku: 'AM-S' }),
    )
    expect(navigateMock).not.toHaveBeenCalled()
  })

  describe('Soulstar Echoes reviews', () => {
    const review: ReviewDto = {
      id: 100,
      productId: 1,
      orderId: 200,
      rating: 5,
      title: 'Absolutely radiant',
      body: 'This amethyst cluster exceeded my expectations.',
      createdAt: '2026-06-01T00:00:00Z',
    }

    const reviewableItem: ReviewableItemDto = {
      orderId: 200,
      productId: 1,
      productSlug: 'amethyst-cluster',
      productName: 'Amethyst Cluster',
      variantLabel: 'Small',
      sku: 'AM-S',
      orderCreatedAt: '2026-05-20T00:00:00Z',
    }

    it('renders real reviews returned by the API', async () => {
      vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
      vi.spyOn(reviewsApi, 'listProductReviews').mockResolvedValue([review])

      renderAt('amethyst-cluster')

      await waitFor(() => expect(screen.getByText('Absolutely radiant')).toBeInTheDocument())
      expect(
        screen.getByText('This amethyst cluster exceeded my expectations.'),
      ).toBeInTheDocument()
    })

    it('hides Soulstar Echoes when there are no reviews and no reviewable item', async () => {
      vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
      vi.spyOn(reviewsApi, 'listProductReviews').mockResolvedValue([])

      renderAt('amethyst-cluster')

      await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())
      expect(screen.queryByRole('heading', { name: /soulstar echoes/i })).not.toBeInTheDocument()
      expect(screen.queryByText(/no echoes yet/i)).not.toBeInTheDocument()
      // Never fabricate reviews to fill the empty state.
      expect(screen.queryByText('Absolutely radiant')).not.toBeInTheDocument()
    })

    it('does not show the write-review form when there is no matching reviewable item', async () => {
      vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
      vi.spyOn(reviewsApi, 'listReviewable').mockResolvedValue([{ ...reviewableItem, productId: 999 }])

      renderAt('amethyst-cluster')

      await waitFor(() => expect(screen.getByRole('heading', { name: 'Amethyst Cluster' })).toBeInTheDocument())
      expect(screen.queryByRole('form', { name: /write a review/i })).not.toBeInTheDocument()
    })

    it('shows the write-review form for a matching reviewable item and submits it', async () => {
      vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
      vi.spyOn(reviewsApi, 'listReviewable').mockResolvedValue([reviewableItem])
      vi.spyOn(reviewsApi, 'listProductReviews').mockResolvedValueOnce([]).mockResolvedValueOnce([review])
      const createSpy = vi.spyOn(reviewsApi, 'createReview').mockResolvedValue(review)

      renderAt('amethyst-cluster')

      await waitFor(() => expect(screen.getByRole('form', { name: /write a review/i })).toBeInTheDocument())

      await userEvent.selectOptions(screen.getByLabelText(/rating/i), '5')
      await userEvent.type(screen.getByLabelText(/title/i), 'Absolutely radiant')
      await userEvent.type(
        screen.getByLabelText(/your reflection/i),
        'This amethyst cluster exceeded my expectations.',
      )
      await userEvent.click(screen.getByRole('button', { name: /submit review/i }))

      await waitFor(() =>
        expect(createSpy).toHaveBeenCalledWith({
          productId: 1,
          orderId: 200,
          rating: 5,
          title: 'Absolutely radiant',
          body: 'This amethyst cluster exceeded my expectations.',
        }),
      )
      // The form hides and the list refreshes once the review is submitted.
      await waitFor(() =>
        expect(screen.queryByRole('form', { name: /write a review/i })).not.toBeInTheDocument(),
      )
      expect(screen.getByText('Absolutely radiant')).toBeInTheDocument()
    })

    it('surfaces an API validation error without crashing', async () => {
      vi.spyOn(catalog, 'getProduct').mockResolvedValue(detail)
      vi.spyOn(reviewsApi, 'listReviewable').mockResolvedValue([reviewableItem])
      const { ApiClientError } = await import('../api/client')
      vi.spyOn(reviewsApi, 'createReview').mockRejectedValue(
        new ApiClientError('VALIDATION_ERROR', 'Title must be 160 characters or fewer.', 400),
      )

      renderAt('amethyst-cluster')
      await waitFor(() => expect(screen.getByRole('form', { name: /write a review/i })).toBeInTheDocument())

      await userEvent.click(screen.getByRole('button', { name: /submit review/i }))

      await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
      expect(screen.getByRole('alert')).toHaveTextContent(/title must be 160 characters or fewer/i)
      expect(screen.getByRole('form', { name: /write a review/i })).toBeInTheDocument()
    })
  })
})
