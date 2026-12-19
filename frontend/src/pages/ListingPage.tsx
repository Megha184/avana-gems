import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import {
  getCollection,
  listCollections,
  listProducts,
  type CollectionDto,
  type PageResponse,
  type ProductListParams,
  type ProductSummary,
} from '../api/catalog'
import { ProductCard } from '../components/ProductCard'

const SORTS: { value: NonNullable<ProductListParams['sort']>; label: string }[] = [
  { value: 'newest', label: 'Newest' },
  { value: 'price_asc', label: 'Price: Low to High' },
  { value: 'price_desc', label: 'Price: High to Low' },
  { value: 'rating', label: 'Top Rated' },
]

const FACET_GROUPS: { type: CollectionDto['collectionType']; heading: string }[] = [
  { type: 'PURPOSE', heading: 'Spiritual Resonance' },
  { type: 'STONE', heading: 'Gemstone Type' },
  { type: 'ZODIAC', heading: 'Zodiac' },
]

export function ListingPage() {
  const { slug } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [page, setPage] = useState<PageResponse<ProductSummary> | null>(null)
  const [title, setTitle] = useState(slug ? '' : 'Shop All')
  const [error, setError] = useState<string | null>(null)
  const [collections, setCollections] = useState<CollectionDto[]>([])
  const [mobileFiltersOpen, setMobileFiltersOpen] = useState(false)

  const sort = (searchParams.get('sort') ?? 'newest') as NonNullable<ProductListParams['sort']>
  const pageNo = Number(searchParams.get('page') ?? '0')
  const inStock = searchParams.get('inStock') === 'true'
  const minPrice = searchParams.get('minPrice') ?? ''
  const maxPrice = searchParams.get('maxPrice') ?? ''
  const q = searchParams.get('q') ?? ''

  useEffect(() => {
    listCollections()
      .then((fetched) => setCollections(fetched))
      .catch(() => {
        // Leave sidebar facets empty if the collections fetch fails.
      })
  }, [])

  // ScrollToTop only reacts to route changes, not the ?page= param — pagination
  // stays on the same route, so scroll to top explicitly when the page changes.
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pageNo])

  const minPriceNum = minPrice.trim() !== '' ? Number(minPrice) : null
  const maxPriceNum = maxPrice.trim() !== '' ? Number(maxPrice) : null
  const invalidPriceRange =
    minPriceNum !== null && maxPriceNum !== null && minPriceNum > maxPriceNum

  useEffect(() => {
    if (invalidPriceRange) return
    let cancelled = false
    setError(null)
    if (slug) setTitle('')
    const load = slug
      ? getCollection(slug, { sort, page: pageNo }).then((res) => {
          if (!cancelled) setTitle(res.collection.name)
          return res.products
        })
      : listProducts({
          sort,
          page: pageNo,
          inStock: inStock || undefined,
          minPrice: minPriceNum !== null && minPriceNum >= 0 ? minPriceNum : undefined,
          maxPrice: maxPriceNum !== null && maxPriceNum >= 0 ? maxPriceNum : undefined,
          q: q || undefined,
        })
    load
      .then((p) => {
        if (!cancelled) setPage(p)
      })
      .catch((e) => {
        if (!cancelled) setError(e instanceof Error ? e.message : 'Failed to load')
      })
    return () => {
      cancelled = true
    }
  }, [slug, sort, pageNo, inStock, minPriceNum, maxPriceNum, invalidPriceRange, q])

  const update = (key: string, value: string | null) => {
    const next = new URLSearchParams(searchParams)
    if (value === null || value === '') next.delete(key)
    else next.set(key, value)
    if (key !== 'page') next.delete('page') // reset to first page on filter change
    setSearchParams(next)
  }

  const updatePrice = (key: 'minPrice' | 'maxPrice', raw: string) => {
    if (raw.trim() === '') {
      update(key, null)
      return
    }
    const parsed = Number(raw)
    if (Number.isNaN(parsed) || parsed < 0) return
    update(key, String(parsed))
  }

  const hasActiveFilters = Boolean(inStock || minPrice || maxPrice || q)

  const clearFilters = () => {
    const next = new URLSearchParams()
    if (sort !== 'newest') next.set('sort', sort)
    setSearchParams(next)
  }

  return (
    <section className="bg-background text-on-surface">
      {/* Category header */}
      <div className="relative py-20 lg:py-32 px-margin-mobile lg:px-margin-desktop overflow-hidden bg-cream-bg">
        <div className="absolute inset-0 pattern-bg" />
        <div className="relative z-10 max-w-4xl">
          <span className="font-label-caps text-label-caps text-primary tracking-[0.2em] mb-4 block uppercase">
            {slug ? 'Curated Collection' : q ? 'Search Results' : 'Sacred Adornments'}
          </span>
          <h1 className="font-display-lg text-display-lg text-on-surface mb-6">
            {!slug && q ? `"${q}"` : title}
          </h1>
          {error && <p className="error text-error">{error}</p>}
        </div>
        <div className="absolute right-0 bottom-0 opacity-20 lg:opacity-40 select-none pointer-events-none transform translate-y-1/4 translate-x-1/4">
          <span className="material-symbols-outlined text-[300px] text-primary" aria-hidden="true">diamond</span>
        </div>
      </div>

      {/* Filters + grid */}
      <div className="flex flex-col lg:flex-row px-margin-mobile lg:px-margin-desktop py-12 gap-8 lg:gap-12">
        <aside className="w-full lg:w-64 shrink-0">
          <button
            type="button"
            className="lg:hidden w-full flex items-center justify-between px-4 py-3 border border-outline-variant/60 font-label-caps text-label-caps text-primary uppercase tracking-widest mb-4"
            aria-expanded={mobileFiltersOpen}
            onClick={() => setMobileFiltersOpen((open) => !open)}
          >
            <span>Filters</span>
            <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
              {mobileFiltersOpen ? 'expand_less' : 'tune'}
            </span>
          </button>
          <div className={`${mobileFiltersOpen ? 'block' : 'hidden'} lg:block sticky top-24 space-y-8`}>
            <h3 className="hidden lg:block font-label-caps text-on-surface mb-4 pb-2 border-b border-outline-variant uppercase">
              Filters
            </h3>
            {FACET_GROUPS.map(({ type, heading }) => {
              const items = collections.filter((c) => c.collectionType === type)
              if (items.length === 0) return null
              return (
                <div key={type}>
                  <p className="text-sm font-bold text-primary mb-3 uppercase tracking-wider">{heading}</p>
                  <div className="flex flex-col gap-2">
                    {items.map((c) => (
                      <Link
                        key={c.slug}
                        to={`/collections/${c.slug}`}
                        className="text-body-md text-on-surface-variant hover:text-on-surface transition-colors"
                      >
                        {c.name}
                      </Link>
                    ))}
                  </div>
                </div>
              )
            })}

            {!slug && (
              <div>
                <p className="text-sm font-bold text-primary mb-3 uppercase tracking-wider">Price Range (₹)</p>
                <div className="flex items-center gap-2">
                  <input
                    type="number"
                    min="0"
                    placeholder="Min ₹"
                    aria-label="Min price"
                    value={minPrice}
                    onChange={(e) => updatePrice('minPrice', e.target.value)}
                    className="w-full rounded border border-outline-variant px-2.5 py-1.5 text-body-md placeholder:text-on-surface-variant/50"
                  />
                  <span className="text-on-surface-variant" aria-hidden="true">–</span>
                  <input
                    type="number"
                    min="0"
                    placeholder="Max ₹"
                    aria-label="Max price"
                    value={maxPrice}
                    onChange={(e) => updatePrice('maxPrice', e.target.value)}
                    className="w-full rounded border border-outline-variant px-2.5 py-1.5 text-body-md placeholder:text-on-surface-variant/50"
                  />
                </div>
                {invalidPriceRange && (
                  <p role="alert" className="text-xs text-error mt-2">
                    Min price cannot exceed Max price.
                  </p>
                )}
              </div>
            )}

            {!slug && hasActiveFilters && (
              <button
                type="button"
                onClick={clearFilters}
                className="font-label-caps text-label-caps text-primary underline underline-offset-4 hover:opacity-70"
              >
                Clear filters
              </button>
            )}

            {!slug && (
              <div>
                <label className="flex items-center gap-3 cursor-pointer group">
                  <input
                    className="rounded border-outline-variant text-primary focus:ring-primary w-4 h-4"
                    type="checkbox"
                    checked={inStock}
                    onChange={(e) => update('inStock', e.target.checked ? 'true' : null)}
                  />
                  <span className="text-body-md text-on-surface-variant group-hover:text-on-surface transition-colors">
                    In stock only
                  </span>
                </label>
              </div>
            )}
          </div>
        </aside>

        <div className="flex-1">
          <div className="flex justify-between items-center mb-8">
            <p className="text-body-md text-on-surface-variant">
              Showing {page?.content.length ?? 0} of {page?.totalElements ?? 0} pieces
            </p>
            <label>
              Sort:{' '}
              <select
                className="bg-transparent border-none text-body-md font-semibold text-on-surface focus:ring-0 cursor-pointer"
                value={sort}
                onChange={(e) => update('sort', e.target.value)}
              >
                {SORTS.map((s) => (
                  <option key={s.value} value={s.value}>{s.label}</option>
                ))}
              </select>
            </label>
          </div>

          {page && page.content.length === 0 && (
            <div className="py-8 space-y-4">
              <p>No products found.</p>
              {hasActiveFilters && (
                <button
                  type="button"
                  onClick={clearFilters}
                  className="px-6 py-2 border border-primary text-primary font-label-caps text-label-caps hover:bg-primary hover:text-on-primary transition-colors"
                >
                  Clear filters
                </button>
              )}
            </div>
          )}
          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-y-12 gap-x-8">
            {page?.content.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>

          {page && page.totalPages > 1 && (
            <div className="mt-20 flex justify-center items-center gap-4">
              <button
                className="rounded-full border border-outline-variant text-on-surface hover:bg-primary hover:text-on-primary transition-all px-4 py-2 disabled:opacity-40 disabled:cursor-not-allowed"
                disabled={pageNo <= 0}
                onClick={() => update('page', String(pageNo - 1))}
              >
                Previous
              </button>
              <span className="text-body-md text-on-surface-variant">
                Page {pageNo + 1} of {page.totalPages}
              </span>
              <button
                className="rounded-full border border-outline-variant text-on-surface hover:bg-primary hover:text-on-primary transition-all px-4 py-2 disabled:opacity-40 disabled:cursor-not-allowed"
                disabled={pageNo + 1 >= page.totalPages}
                onClick={() => update('page', String(pageNo + 1))}
              >
                Next
              </button>
            </div>
          )}
        </div>
      </div>
    </section>
  )
}
