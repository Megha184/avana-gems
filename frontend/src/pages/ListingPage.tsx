import { useEffect, useState } from 'react'
import { useParams, useSearchParams } from 'react-router-dom'
import {
  getCollection,
  listProducts,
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

export function ListingPage() {
  const { slug } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [page, setPage] = useState<PageResponse<ProductSummary> | null>(null)
  const [title, setTitle] = useState(slug ? '' : 'Shop All')
  const [error, setError] = useState<string | null>(null)

  const sort = (searchParams.get('sort') ?? 'newest') as NonNullable<ProductListParams['sort']>
  const pageNo = Number(searchParams.get('page') ?? '0')
  const inStock = searchParams.get('inStock') === 'true'

  useEffect(() => {
    let cancelled = false
    setError(null)
    if (slug) setTitle('')
    const load = slug
      ? getCollection(slug, { sort, page: pageNo }).then((res) => {
          if (!cancelled) setTitle(res.collection.name)
          return res.products
        })
      : listProducts({ sort, page: pageNo, inStock: inStock || undefined })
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
  }, [slug, sort, pageNo, inStock])

  const update = (key: string, value: string | null) => {
    const next = new URLSearchParams(searchParams)
    if (value === null || value === '') next.delete(key)
    else next.set(key, value)
    if (key !== 'page') next.delete('page') // reset to first page on filter change
    setSearchParams(next)
  }

  return (
    <section className="listing">
      <h1>{title}</h1>
      {error && <p className="error">{error}</p>}
      <div className="catalog-controls">
        <label>
          Sort:{' '}
          <select value={sort} onChange={(e) => update('sort', e.target.value)}>
            {SORTS.map((s) => (
              <option key={s.value} value={s.value}>{s.label}</option>
            ))}
          </select>
        </label>
        {!slug && (
          <label>
            <input
              type="checkbox"
              checked={inStock}
              onChange={(e) => update('inStock', e.target.checked ? 'true' : null)}
            />{' '}
            In stock only
          </label>
        )}
      </div>

      {page && page.content.length === 0 && <p>No products found.</p>}
      <div className="product-grid">
        {page?.content.map((p) => <ProductCard key={p.id} product={p} />)}
      </div>

      {page && page.totalPages > 1 && (
        <div className="pagination">
          <button disabled={pageNo <= 0} onClick={() => update('page', String(pageNo - 1))}>
            Previous
          </button>
          <span>Page {pageNo + 1} of {page.totalPages}</span>
          <button
            disabled={pageNo + 1 >= page.totalPages}
            onClick={() => update('page', String(pageNo + 1))}
          >
            Next
          </button>
        </div>
      )}
    </section>
  )
}
