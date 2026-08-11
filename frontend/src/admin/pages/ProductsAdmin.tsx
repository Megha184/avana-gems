import { useEffect, useState, type FormEvent } from 'react'
import {
  listProducts,
  listCollections,
  getProduct,
  type ProductSummary,
  type CollectionDto,
} from '../../api/catalog'
import { createProduct, updateProduct, type ProductWriteRequest, type VariantWrite } from '../../api/admin/catalog'
import { uploadMedia } from '../../api/admin/media'
import { ApiClientError } from '../../api/client'
import { formatInr } from '../../lib/format'

const slugify = (s: string) =>
  s.toLowerCase().trim().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '')

const emptyVariant = (): VariantWrite => ({ label: '', mrp: 0, sellingPrice: 0, stockQty: 1, sku: '' })
const isVideo = (url: string) => /\.(mp4|webm|mov)$/i.test(url)

export function ProductsAdmin() {
  const [products, setProducts] = useState<ProductSummary[]>([])
  const [collections, setCollections] = useState<CollectionDto[]>([])
  const [showForm, setShowForm] = useState(false)
  const [editingId, setEditingId] = useState<number | null>(null)

  // form state
  const [name, setName] = useState('')
  const [slug, setSlug] = useState('')
  const [slugTouched, setSlugTouched] = useState(false)
  const [description, setDescription] = useState('')
  const [certificationLabel, setCertificationLabel] = useState('')
  const [sellingFast, setSellingFast] = useState(false)
  const [images, setImages] = useState<string[]>([])
  const [selectedCollections, setSelectedCollections] = useState<string[]>([])
  const [variants, setVariants] = useState<VariantWrite[]>([emptyVariant()])
  const [uploading, setUploading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const refresh = () => {
    listProducts({ size: 100 }).then((p) => setProducts(p.content)).catch(() => {})
  }
  useEffect(() => {
    refresh()
    listCollections().then(setCollections).catch(() => {})
  }, [])

  const onName = (v: string) => {
    setName(v)
    if (!slugTouched && editingId === null) setSlug(slugify(v))
  }

  const resetForm = () => {
    setEditingId(null)
    setName(''); setSlug(''); setSlugTouched(false); setDescription(''); setCertificationLabel('')
    setSellingFast(false); setImages([]); setSelectedCollections([]); setVariants([emptyVariant()])
    setError(null)
  }

  const startCreate = () => {
    resetForm(); setNotice(null); setShowForm(true)
  }

  const startEdit = async (summary: ProductSummary) => {
    setNotice(null); setError(null)
    try {
      const d = await getProduct(summary.slug)
      setEditingId(d.id)
      setName(d.name)
      setSlug(d.slug)
      setSlugTouched(true)
      setDescription(d.description ?? '')
      setCertificationLabel(d.certificationLabel ?? '')
      setSellingFast(d.sellingFast)
      setImages(d.images.map((i) => i.url))
      setSelectedCollections(d.collections.map((c) => c.slug))
      setVariants(
        d.variants.map((v) => ({ label: v.label, mrp: v.mrp, sellingPrice: v.sellingPrice, stockQty: v.stockQty, sku: v.sku })),
      )
      setShowForm(true)
      window.scrollTo({ top: 0, behavior: 'smooth' })
    } catch {
      setError('Could not load that product to edit.')
    }
  }

  const onUpload = async (fileList: FileList | null) => {
    if (!fileList || fileList.length === 0) return
    setError(null)
    setUploading(true)
    try {
      for (const file of Array.from(fileList)) {
        const { url } = await uploadMedia(file)
        setImages((prev) => [...prev, url])
      }
    } catch (e) {
      setError(e instanceof ApiClientError ? e.message : 'Upload failed. Please try again.')
    } finally {
      setUploading(false)
    }
  }

  const updateVariant = (i: number, patch: Partial<VariantWrite>) =>
    setVariants((vs) => vs.map((v, idx) => (idx === i ? { ...v, ...patch } : v)))
  const toggleCollection = (s: string) =>
    setSelectedCollections((cur) => (cur.includes(s) ? cur.filter((x) => x !== s) : [...cur, s]))

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null); setNotice(null)
    const req: ProductWriteRequest = {
      name,
      slug,
      description: description || null,
      certificationLabel: certificationLabel || null,
      sellingFast,
      active: true,
      collectionSlugs: selectedCollections,
      images: images.map((url, sortOrder) => ({ url, sortOrder })),
      variants: variants.map((v) => ({
        label: v.label,
        mrp: Number(v.mrp),
        sellingPrice: Number(v.sellingPrice),
        stockQty: Number(v.stockQty),
        sku: v.sku,
      })),
    }
    setSaving(true)
    try {
      if (editingId !== null) {
        await updateProduct(editingId, req)
        setNotice(`"${name}" was updated.`)
      } else {
        await createProduct(req)
        setNotice(`"${name}" was published.`)
      }
      resetForm()
      setShowForm(false)
      refresh()
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Could not save the product.')
    } finally {
      setSaving(false)
    }
  }

  const inputCls =
    'rounded-lg border border-outline-variant bg-pearl-white px-3 py-2 font-body-md text-body-md text-on-surface focus:border-primary focus:ring-1 focus:ring-primary outline-none w-full'
  const labelCls = 'font-label-caps text-label-caps text-on-surface-variant'

  return (
    <section aria-label="Products">
      <div className="flex items-center justify-between mb-6">
        <h2 className="font-headline-md text-headline-md text-primary">Products</h2>
        <button
          type="button"
          onClick={() => (showForm ? (setShowForm(false), resetForm()) : startCreate())}
          className="rounded-full bg-primary px-5 py-2 font-label-caps text-label-caps text-on-primary hover:opacity-95 active:scale-[0.98]"
        >
          {showForm ? 'Close' : 'New product'}
        </button>
      </div>

      {notice && (
        <p className="mb-4 rounded-lg bg-emerald-accent/15 border border-emerald-accent/40 px-4 py-3 font-body-md text-sm text-on-surface">
          {notice}
        </p>
      )}

      {showForm && (
        <form onSubmit={onSubmit} className="mb-10 rounded-xl border border-outline-variant/50 bg-surface-container-low p-6 flex flex-col gap-5">
          <p className="font-headline-md text-base text-on-surface">
            {editingId !== null ? `Editing: ${name}` : 'New product'}
          </p>
          <div className="grid md:grid-cols-2 gap-5">
            <label className="flex flex-col gap-1">
              <span className={labelCls}>Name</span>
              <input className={inputCls} value={name} onChange={(e) => onName(e.target.value)} required />
            </label>
            <label className="flex flex-col gap-1">
              <span className={labelCls}>Slug (URL){editingId !== null ? ' — cannot change' : ''}</span>
              <input className={inputCls} value={slug} onChange={(e) => { setSlug(slugify(e.target.value)); setSlugTouched(true) }} required disabled={editingId !== null} />
            </label>
          </div>

          <label className="flex flex-col gap-1">
            <span className={labelCls}>Description</span>
            <textarea className={inputCls} rows={4} value={description} onChange={(e) => setDescription(e.target.value)} />
          </label>

          <div className="grid md:grid-cols-2 gap-5">
            <label className="flex flex-col gap-1">
              <span className={labelCls}>Certification label</span>
              <input className={inputCls} value={certificationLabel} onChange={(e) => setCertificationLabel(e.target.value)} placeholder="e.g. Lab Certified · Natural" />
            </label>
            <label className="flex items-center gap-2 mt-6">
              <input type="checkbox" checked={sellingFast} onChange={(e) => setSellingFast(e.target.checked)} />
              <span className="font-body-md text-body-md text-on-surface">Show "Selling Fast" badge</span>
            </label>
          </div>

          {/* Media upload */}
          <div className="flex flex-col gap-2">
            <span className={labelCls}>Photos / videos (first photo is the card image)</span>
            <input type="file" accept="image/*,video/*" multiple onChange={(e) => onUpload(e.target.files)} className="font-body-md text-sm" />
            {uploading && <span className="text-sm text-on-surface-variant">Uploading…</span>}
            {images.length > 0 && (
              <div className="flex flex-wrap gap-3 mt-2">
                {images.map((url, i) => (
                  <div key={url + i} className="relative">
                    {isVideo(url) ? (
                      <video src={url} className="w-20 h-24 object-cover rounded-lg border border-outline-variant" muted />
                    ) : (
                      <img src={url} alt="" className="w-20 h-24 object-cover rounded-lg border border-outline-variant" />
                    )}
                    <button type="button" aria-label="Remove" onClick={() => setImages((prev) => prev.filter((_, idx) => idx !== i))}
                      className="absolute -top-2 -right-2 w-5 h-5 rounded-full bg-error text-on-error text-xs leading-none">×</button>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Collections */}
          {collections.length > 0 && (
            <div className="flex flex-col gap-2">
              <span className={labelCls}>Collections</span>
              <div className="flex flex-wrap gap-2">
                {collections.map((c) => (
                  <button key={c.id} type="button" onClick={() => toggleCollection(c.slug)}
                    className={`px-3 py-1 rounded-full text-xs font-label-caps border ${
                      selectedCollections.includes(c.slug) ? 'bg-primary text-on-primary border-primary' : 'border-outline-variant text-on-surface-variant'
                    }`}>
                    {c.name}
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Variants */}
          <div className="flex flex-col gap-3">
            <span className={labelCls}>Options / stones (each with its own price &amp; stock)</span>
            {variants.map((v, i) => (
              <div key={i} className="grid grid-cols-2 md:grid-cols-5 gap-2 items-end">
                <label className="flex flex-col gap-1"><span className="text-[10px] text-on-surface-variant">Label</span>
                  <input className={inputCls} value={v.label} onChange={(e) => updateVariant(i, { label: e.target.value })} placeholder="Standard" required /></label>
                <label className="flex flex-col gap-1"><span className="text-[10px] text-on-surface-variant">MRP (₹)</span>
                  <input className={inputCls} type="number" min={0} value={v.mrp} onChange={(e) => updateVariant(i, { mrp: Number(e.target.value) })} required /></label>
                <label className="flex flex-col gap-1"><span className="text-[10px] text-on-surface-variant">Selling (₹)</span>
                  <input className={inputCls} type="number" min={0} value={v.sellingPrice} onChange={(e) => updateVariant(i, { sellingPrice: Number(e.target.value) })} required /></label>
                <label className="flex flex-col gap-1"><span className="text-[10px] text-on-surface-variant">Stock</span>
                  <input className={inputCls} type="number" min={0} value={v.stockQty} onChange={(e) => updateVariant(i, { stockQty: Number(e.target.value) })} required /></label>
                <label className="flex flex-col gap-1"><span className="text-[10px] text-on-surface-variant">SKU</span>
                  <input className={inputCls} value={v.sku} onChange={(e) => updateVariant(i, { sku: e.target.value })} placeholder="RQB-STD" required /></label>
              </div>
            ))}
            <button type="button" onClick={() => setVariants((vs) => [...vs, emptyVariant()])}
              className="self-start font-label-caps text-label-caps text-primary underline underline-offset-4">+ Add another option</button>
          </div>

          {error && <p role="alert" className="rounded-lg bg-error-container px-4 py-3 text-sm text-on-error-container">{error}</p>}

          <div className="flex gap-3">
            <button type="submit" disabled={saving || uploading}
              className="rounded-full bg-primary px-8 py-3 font-label-caps text-label-caps text-on-primary hover:opacity-95 active:scale-[0.98] disabled:opacity-50">
              {saving ? 'Saving…' : editingId !== null ? 'Save changes' : 'Publish product'}
            </button>
            <button type="button" onClick={() => { setShowForm(false); resetForm() }}
              className="rounded-full border border-outline-variant px-6 py-3 font-label-caps text-label-caps text-on-surface-variant hover:border-primary">Cancel</button>
          </div>
        </form>
      )}

      {/* Product list */}
      <div className="rounded-xl border border-outline-variant/40 divide-y divide-outline-variant/30">
        {products.length === 0 ? (
          <p className="p-6 text-on-surface-variant">No products yet.</p>
        ) : (
          products.map((p) => (
            <div key={p.id} className="flex items-center gap-4 p-4">
              {p.imageUrl && <img src={p.imageUrl} alt="" className="w-12 h-14 object-cover rounded bg-surface-container-low" />}
              <span className="flex-1 font-headline-md text-base text-on-surface">{p.name}</span>
              <span className="text-primary font-semibold">{formatInr(p.sellingPrice)}</span>
              {p.soldOut && <span className="text-xs font-label-caps text-error">SOLD OUT</span>}
              <button type="button" onClick={() => startEdit(p)}
                className="rounded-full border border-primary-container text-primary px-4 py-1.5 font-label-caps text-label-caps hover:bg-primary-fixed/40">
                Edit
              </button>
            </div>
          ))
        )}
      </div>
    </section>
  )
}
