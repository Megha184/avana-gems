import { useCallback, useEffect, useMemo, useState } from 'react'
import { listProducts, getProduct, type ProductDetail } from '../../api/catalog'
import { updateProduct, type ProductWriteRequest } from '../../api/admin/catalog'
import { ApiClientError } from '../../api/client'

/**
 * Admin inventory page: a flat, searchable view of every variant's stock
 * across the catalog, with inline stock edits. There is no dedicated stock
 * endpoint — a save reuses the cached ProductDetail to rebuild the full
 * ProductWriteRequest with only that variant's stockQty changed (Requirement 7.4).
 */

const LOW_STOCK_THRESHOLD = 3

interface Row {
  product: ProductDetail
  variantIndex: number
}

const TH_CLASS = 'font-label-caps text-label-caps text-secondary text-left px-3 py-2'
const TD_CLASS = 'px-3 py-2 text-primary border-t border-outline-variant/20'

function toWriteRequest(product: ProductDetail): ProductWriteRequest {
  return {
    name: product.name,
    slug: product.slug,
    description: product.description,
    certificationLabel: product.certificationLabel,
    sellingFast: product.sellingFast,
    active: true,
    collectionSlugs: product.collections.map((c) => c.slug),
    images: product.images.map((i) => ({ url: i.url, sortOrder: i.sortOrder })),
    variants: product.variants.map((v) => ({
      label: v.label,
      mrp: v.mrp,
      sellingPrice: v.sellingPrice,
      stockQty: v.stockQty,
      sku: v.sku,
    })),
  }
}

export function InventoryAdmin() {
  const [products, setProducts] = useState<ProductDetail[]>([])
  const [loading, setLoading] = useState(true)
  const [listError, setListError] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  const [drafts, setDrafts] = useState<Record<string, string>>({})
  const [savingKey, setSavingKey] = useState<string | null>(null)
  const [rowError, setRowError] = useState<Record<string, string>>({})
  const [notice, setNotice] = useState<string | null>(null)

  const refetch = useCallback(async () => {
    try {
      const summaries = await listProducts({ size: 200 })
      const details = await Promise.all(summaries.content.map((p) => getProduct(p.slug)))
      setProducts(details)
      setListError(null)
    } catch (e) {
      setListError(e instanceof ApiClientError ? e.message : 'Could not load inventory.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void refetch()
  }, [refetch])

  const rows = useMemo<Row[]>(() => {
    const q = search.trim().toLowerCase()
    const filtered = q ? products.filter((p) => p.name.toLowerCase().includes(q)) : products
    return filtered
      .flatMap((product) => product.variants.map((_, variantIndex) => ({ product, variantIndex })))
      .sort((a, b) => a.product.variants[a.variantIndex].stockQty - b.product.variants[b.variantIndex].stockQty)
  }, [products, search])

  const rowKey = (r: Row) => `${r.product.id}-${r.variantIndex}`

  const draftValue = (r: Row) => {
    const key = rowKey(r)
    return drafts[key] ?? String(r.product.variants[r.variantIndex].stockQty)
  }

  const isDirty = (r: Row) => Number(draftValue(r)) !== r.product.variants[r.variantIndex].stockQty

  const handleSave = async (r: Row) => {
    const key = rowKey(r)
    const value = Number(draftValue(r))
    if (!Number.isInteger(value) || value < 0) {
      setRowError((prev) => ({ ...prev, [key]: 'Stock must be a non-negative whole number.' }))
      return
    }
    setRowError((prev) => {
      const next = { ...prev }
      delete next[key]
      return next
    })
    setSavingKey(key)
    setNotice(null)
    try {
      const req = toWriteRequest(r.product)
      req.variants[r.variantIndex] = { ...req.variants[r.variantIndex], stockQty: value }
      const updated = await updateProduct(r.product.id, req)
      setProducts((prev) => prev.map((p) => (p.id === updated.id ? updated : p)))
      setDrafts((prev) => {
        const next = { ...prev }
        delete next[key]
        return next
      })
      setNotice(`Stock updated for ${r.product.name} — ${r.product.variants[r.variantIndex].label}.`)
    } catch (e) {
      setRowError((prev) => ({
        ...prev,
        [key]: e instanceof ApiClientError ? e.message : 'Could not save this stock change.',
      }))
    } finally {
      setSavingKey(null)
    }
  }

  const lowStockCount = useMemo(
    () => products.flatMap((p) => p.variants).filter((v) => v.stockQty <= LOW_STOCK_THRESHOLD && v.stockQty > 0).length,
    [products],
  )
  const outOfStockCount = useMemo(
    () => products.flatMap((p) => p.variants).filter((v) => v.stockQty === 0).length,
    [products],
  )

  return (
    <section aria-label="Inventory">
      <div className="flex items-center justify-between mb-6 flex-wrap gap-4">
        <h2 className="font-headline-md text-headline-md text-primary">Inventory</h2>
        <div className="flex gap-4 text-sm">
          {outOfStockCount > 0 && (
            <span className="font-label-caps text-label-caps text-error">{outOfStockCount} out of stock</span>
          )}
          {lowStockCount > 0 && (
            <span className="font-label-caps text-label-caps text-amber-600">{lowStockCount} low stock</span>
          )}
        </div>
      </div>

      <input
        type="search"
        placeholder="Search by product name…"
        value={search}
        onChange={(e) => setSearch(e.target.value)}
        className="w-full max-w-sm mb-6 border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300"
      />

      {notice && (
        <p className="mb-4 rounded-lg bg-emerald-accent/15 border border-emerald-accent/40 px-4 py-3 font-body-md text-sm text-on-surface">
          {notice}
        </p>
      )}

      {loading ? (
        <p className="text-secondary">Loading inventory…</p>
      ) : listError ? (
        <p role="alert" className="text-error">
          {listError}
        </p>
      ) : rows.length === 0 ? (
        <p className="text-secondary">No variants match.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full border border-outline-variant/30">
            <thead>
              <tr>
                <th className={TH_CLASS}>Product</th>
                <th className={TH_CLASS}>Option</th>
                <th className={TH_CLASS}>SKU</th>
                <th className={TH_CLASS}>Stock</th>
                <th className={TH_CLASS}>Status</th>
                <th className={TH_CLASS}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((r) => {
                const key = rowKey(r)
                const variant = r.product.variants[r.variantIndex]
                const dirty = isDirty(r)
                return (
                  <tr key={key}>
                    <td className={TD_CLASS}>{r.product.name}</td>
                    <td className={TD_CLASS}>{variant.label}</td>
                    <td className={TD_CLASS}>{variant.sku}</td>
                    <td className={TD_CLASS}>
                      <input
                        type="number"
                        min={0}
                        step={1}
                        value={draftValue(r)}
                        onChange={(e) => setDrafts((prev) => ({ ...prev, [key]: e.target.value }))}
                        className="w-20 border border-outline-variant/40 bg-transparent px-2 py-1 text-primary focus:outline-none focus:border-primary transition-colors duration-300"
                        aria-label={`Stock for ${r.product.name} ${variant.label}`}
                      />
                      {rowError[key] && (
                        <p role="alert" className="text-error text-xs mt-1">
                          {rowError[key]}
                        </p>
                      )}
                    </td>
                    <td className={TD_CLASS}>
                      {variant.stockQty === 0 ? (
                        <span className="font-label-caps text-label-caps text-error">Out of stock</span>
                      ) : variant.stockQty <= LOW_STOCK_THRESHOLD ? (
                        <span className="font-label-caps text-label-caps text-amber-600">Low stock</span>
                      ) : (
                        <span className="font-label-caps text-label-caps text-secondary">In stock</span>
                      )}
                    </td>
                    <td className={TD_CLASS}>
                      <button
                        type="button"
                        disabled={!dirty || savingKey === key}
                        onClick={() => void handleSave(r)}
                        className="font-label-caps text-label-caps text-primary hover:opacity-70 transition-opacity duration-300 disabled:opacity-30 disabled:cursor-not-allowed"
                      >
                        {savingKey === key ? 'Saving…' : 'Save'}
                      </button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
