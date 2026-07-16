// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { getProduct, listProducts } from './catalog'

function mockJson(body: unknown) {
  return Promise.resolve({
    ok: true,
    status: 200,
    json: () => Promise.resolve(body),
  } as Response)
}

afterEach(() => {
  vi.restoreAllMocks()
  localStorage.clear()
})

describe('listProducts', () => {
  it('builds a query string from params and returns the page', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 }),
    )
    await listProducts({ collection: 'love', sort: 'price_asc', inStock: true, page: 1 })
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).toContain('/api/products?')
    expect(url).toContain('collection=love')
    expect(url).toContain('sort=price_asc')
    expect(url).toContain('inStock=true')
    expect(url).toContain('page=1')
  })

  it('omits undefined params', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ content: [], page: 0, size: 12, totalElements: 0, totalPages: 0 }),
    )
    await listProducts()
    const url = fetchSpy.mock.calls[0][0] as string
    expect(url).not.toContain('collection=')
    expect(url).not.toContain('undefined')
  })
})

describe('getProduct', () => {
  it('requests the slug path', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockReturnValue(
      mockJson({ id: 1, slug: 'rose', variants: [], images: [], collections: [], related: [] }),
    )
    const p = await getProduct('rose')
    expect(fetchSpy.mock.calls[0][0]).toBe('/api/products/rose')
    expect(p.slug).toBe('rose')
  })
})
