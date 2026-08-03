// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createProduct, updateCollection, updateProduct } from './catalog'
import { getAdminOrder, listAdminOrders, refundOrder, transitionOrder } from './orders'
import { createCoupon, deactivateCoupon, listCoupons, updateCoupon } from './coupons'
import { listReviews, moderateReview } from './reviews'
import { deleteContentBlock, listContentBlocks, upsertContentBlock } from './content'
import { getBestSellers, getRevenueOverTime, getSalesTotals } from './reports'

function mockJson(body: unknown, status = 200) {
  return Promise.resolve({
    ok: status < 400,
    status,
    json: () => Promise.resolve(body),
  } as Response)
}

function mockNoContent() {
  return Promise.resolve({
    ok: true,
    status: 204,
    headers: new Headers({ 'content-length': '0' }),
    json: () => Promise.reject(new Error('no body')),
  } as unknown as Response)
}

const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

afterEach(() => {
  vi.restoreAllMocks()
  localStorage.clear()
})

describe('admin catalog client', () => {
  it('creates a product via POST /api/admin/products', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson({ id: 1, slug: 'rose' }))
    await createProduct({
      name: 'Rose', slug: 'rose', sellingFast: false, active: true,
      variants: [{ label: 'S', mrp: 100, sellingPrice: 90, stockQty: 5, sku: 'R-S' }],
    })
    const [url, init] = fetchSpy.mock.calls[0]
    expect(url).toBe('/api/admin/products')
    expect(init?.method).toBe('POST')
    expect(JSON.parse(init?.body as string).variants[0].sku).toBe('R-S')
  })

  it('updates a product via PUT /api/admin/products/{id}', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson({ id: 7 }))
    await updateProduct(7, {
      name: 'Rose', slug: 'rose', sellingFast: false, active: true,
      variants: [{ label: 'S', mrp: 100, sellingPrice: 90, stockQty: 3, sku: 'R-S' }],
    })
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/admin/products/7')
    expect(fetchSpy.mock.calls[0][1]?.method).toBe('PUT')
  })

  it('updates a collection via PUT /api/admin/collections/{id}', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson({ id: 2 }))
    await updateCollection(2, { name: 'Love', slug: 'love', collectionType: 'PURPOSE', sortOrder: 0, active: true })
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/admin/collections/2')
    expect(fetchSpy.mock.calls[0][1]?.method).toBe('PUT')
  })
})

describe('admin orders client', () => {
  it('builds list filters into the query string and omits absent ones', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson(emptyPage))
    await listAdminOrders({ status: 'PAID', page: 2 })
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).toContain('/api/admin/orders?')
    expect(url).toContain('status=PAID')
    expect(url).toContain('page=2')
    expect(url).not.toContain('paymentMode=')
    expect(url).not.toContain('undefined')
  })

  it('fetches order detail by id', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ id: 5, status: 'PAID', nextTransitions: ['FULFILLED', 'CANCELLED', 'REFUNDED'] }))
    const detail = await getAdminOrder(5)
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/admin/orders/5')
    expect(detail.nextTransitions).toContain('FULFILLED')
  })

  it('posts a transition with tracking fields', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson({ id: 5, status: 'SHIPPED' }))
    await transitionOrder(5, { target: 'SHIPPED', trackingRef: 'TRK1', courier: 'BlueDart' })
    const [url, init] = fetchSpy.mock.calls[0]
    expect(url).toBe('/api/admin/orders/5/transition')
    expect(init?.method).toBe('POST')
    expect(JSON.parse(init?.body as string)).toEqual({ target: 'SHIPPED', trackingRef: 'TRK1', courier: 'BlueDart' })
  })

  it('posts a refund and resolves on 204', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockNoContent())
    await expect(refundOrder(5, { reason: 'damaged' })).resolves.toBeUndefined()
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/admin/orders/5/refund')
  })

  it('surfaces the {code, message} error body', async () => {
    vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ code: 'INVALID_STATUS_TRANSITION', message: 'not allowed' }, 422))
    await expect(transitionOrder(5, { target: 'DELIVERED' }))
      .rejects.toMatchObject({ code: 'INVALID_STATUS_TRANSITION', message: 'not allowed', status: 422 })
  })
})

describe('admin coupons client', () => {
  it('lists, creates, updates, and deactivates via /api/admin/coupons', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
      .mockReturnValueOnce(mockJson([]))
      .mockReturnValueOnce(mockJson({ id: 1, code: 'SAVE10' }))
      .mockReturnValueOnce(mockJson({ id: 1, code: 'SAVE10' }))
      .mockReturnValueOnce(mockNoContent())
    await listCoupons()
    await createCoupon({ code: 'SAVE10', type: 'PERCENT', value: 10 })
    await updateCoupon(1, { code: 'SAVE10', type: 'PERCENT', value: 15 })
    await deactivateCoupon(1)
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/admin/coupons')
    expect(fetchSpy.mock.calls[1][1]?.method).toBe('POST')
    expect(fetchSpy.mock.calls[2][0]).toBe('/api/admin/coupons/1')
    expect(fetchSpy.mock.calls[2][1]?.method).toBe('PUT')
    expect(fetchSpy.mock.calls[3][0]).toBe('/api/admin/coupons/1')
    expect(fetchSpy.mock.calls[3][1]?.method).toBe('DELETE')
  })
})

describe('admin reviews client', () => {
  it('filters the moderation queue by status and pagination', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson(emptyPage))
    await listReviews({ status: 'PENDING', page: 1, size: 50 })
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).toContain('/api/admin/reviews?')
    expect(url).toContain('status=PENDING')
    expect(url).toContain('page=1')
    expect(url).toContain('size=50')
  })

  it('posts a moderation decision', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson({ id: 9, status: 'APPROVED' }))
    await moderateReview(9, 'APPROVED')
    const [url, init] = fetchSpy.mock.calls[0]
    expect(url).toBe('/api/admin/reviews/9/moderate')
    expect(JSON.parse(init?.body as string)).toEqual({ decision: 'APPROVED' })
  })
})

describe('admin content client', () => {
  it('lists, upserts, and deletes content blocks', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
      .mockReturnValueOnce(mockJson([]))
      .mockReturnValueOnce(mockJson({ id: 1, blockKey: 'faq-1' }))
      .mockReturnValueOnce(mockNoContent())
    await listContentBlocks()
    await upsertContentBlock({ blockKey: 'faq-1', type: 'FAQ', payload: { q: 'Q', a: 'A' }, sortOrder: 0, active: true })
    await deleteContentBlock('faq-1')
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/admin/content')
    expect(fetchSpy.mock.calls[1][0]).toBe('/api/admin/content')
    expect(fetchSpy.mock.calls[1][1]?.method).toBe('PUT')
    expect(fetchSpy.mock.calls[2][0]).toBe('/api/admin/content/faq-1')
    expect(fetchSpy.mock.calls[2][1]?.method).toBe('DELETE')
  })
})

describe('admin reports client', () => {
  it('passes from/to on sales totals', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ orderCount: 0, revenue: 0, gstTotal: 0, averageOrderValue: 0, refundedCount: 0, refundedRevenue: 0 }))
    await getSalesTotals('2025-01-01', '2025-01-31')
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).toContain('/api/admin/reports/sales-totals?')
    expect(url).toContain('from=2025-01-01')
    expect(url).toContain('to=2025-01-31')
  })

  it('passes granularity and defaults to day', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson([]))
    await getRevenueOverTime('2025-01-01', '2025-01-31', 'week')
    expect(fetchSpy.mock.calls[0][0]).toContain('granularity=week')
    await getRevenueOverTime('2025-01-01', '2025-01-31')
    expect(fetchSpy.mock.calls[1][0]).toContain('granularity=day')
  })

  it('passes metric and limit on best sellers, omitting absent options', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(mockJson([]))
    await getBestSellers('2025-01-01', '2025-01-31', { metric: 'revenue', limit: 5 })
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).toContain('/api/admin/reports/best-sellers?')
    expect(url).toContain('metric=revenue')
    expect(url).toContain('limit=5')
    await getBestSellers('2025-01-01', '2025-01-31')
    expect(fetchSpy.mock.calls[1][0]).not.toContain('metric=')
  })
})
