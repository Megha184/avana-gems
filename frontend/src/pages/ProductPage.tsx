import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { getProduct, type ProductDetail, type VariantDto } from '../api/catalog'
import {
  createReview,
  listProductReviews,
  listReviewable,
  type ReviewableItemDto,
  type ReviewDto,
} from '../api/reviews'
import { ApiClientError } from '../api/client'
import { ProductCard } from '../components/ProductCard'
import { Rating } from '../components/Rating'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'
import { formatInr, hasDiscount } from '../lib/format'

const MIN_RATING = 1
const MAX_RATING = 5
const ADD_TO_CART_ERROR_MESSAGE = 'Could not add this item to your cart. Please try again.'

function formatReviewDate(iso: string): string {
  return new Date(iso).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })
}

const ENERGY_BENEFITS = [
  { icon: 'compost', label: 'Emotional Protection & Tranquility' },
  { icon: 'self_improvement', label: 'Deepens Meditative Focus' },
  { icon: 'bolt', label: 'Amplifies Personal Intention' },
]

const TRUST_ROW = [
  { icon: 'eco', label: 'ETHICALLY SOURCED' },
  { icon: 'diamond', label: 'AA+ GRADE CRYSTALS' },
  { icon: 'handyman', label: 'HAND CRAFTED' },
]

export function ProductPage() {
  const { slug } = useParams()
  const navigate = useNavigate()
  const { user } = useAuth()
  const { add } = useCart()
  const [product, setProduct] = useState<ProductDetail | null>(null)
  const [selectedSku, setSelectedSku] = useState<string | null>(null)
  const [selectedImageIndex, setSelectedImageIndex] = useState(0)
  const [notFound, setNotFound] = useState(false)
  const [loadError, setLoadError] = useState(false)
  const [reloadNonce, setReloadNonce] = useState(0)
  const [reviews, setReviews] = useState<ReviewDto[] | null>(null)
  const [reviewableItem, setReviewableItem] = useState<ReviewableItemDto | null>(null)
  const [reviewRating, setReviewRating] = useState(MAX_RATING)
  const [reviewTitle, setReviewTitle] = useState('')
  const [reviewBody, setReviewBody] = useState('')
  const [reviewError, setReviewError] = useState<string | null>(null)
  const [submittingReview, setSubmittingReview] = useState(false)
  const [addToCartError, setAddToCartError] = useState<string | null>(null)
  const [addedNotice, setAddedNotice] = useState(false)

  useEffect(() => {
    if (!slug) return
    let cancelled = false
    setProduct(null)
    setNotFound(false)
    setLoadError(false)
    setReviews(null)
    setReviewableItem(null)
    getProduct(slug)
      .then((p) => {
        if (cancelled) return
        setProduct(p)
        setSelectedSku(p.variants[0]?.sku ?? null)
        // Show the first clean product photo by default; videos remain selectable in thumbnails.
        const photoIdx = p.images.findIndex((im) => !/\.(mp4|webm|mov)$/i.test(im.url))
        setSelectedImageIndex(photoIdx >= 0 ? photoIdx : 0)
      })
      .catch((e: { status?: number }) => {
        if (cancelled) return
        if (e.status === 404) setNotFound(true)
        else setLoadError(true)
      })
    return () => {
      cancelled = true
    }
  }, [slug, reloadNonce])

  const refreshReviews = (targetSlug: string) => {
    // Reviews are a nice-to-have on this page — never block rendering the
    // product itself if this fetch fails (spec: degrade gracefully).
    listProductReviews(targetSlug)
      .then(setReviews)
      .catch(() => {})
  }

  useEffect(() => {
    if (!slug) return
    refreshReviews(slug)
  }, [slug])

  useEffect(() => {
    if (!user || !product) {
      setReviewableItem(null)
      return
    }
    let cancelled = false
    listReviewable()
      .then((items) => {
        if (cancelled) return
        setReviewableItem(items.find((item) => item.productId === product.id) ?? null)
      })
      .catch(() => {
        if (!cancelled) setReviewableItem(null)
      })
    return () => {
      cancelled = true
    }
  }, [user, product?.id])

  useEffect(() => {
    if (product) {
      document.title = `${product.name} — Avana Gems`
      return
    }
    if (notFound) {
      document.title = 'Product Not Found — Avana Gems'
      const meta = document.createElement('meta')
      meta.name = 'robots'
      meta.content = 'noindex'
      document.head.appendChild(meta)
      return () => {
        meta.remove()
      }
    }
  }, [product, notFound])

  if (notFound)
    return (
      <div className="max-w-md mx-auto px-margin-mobile md:px-margin-desktop py-section-gap text-center min-h-[60vh] flex flex-col items-center justify-center">
        <span className="material-symbols-outlined text-primary text-[48px] mb-4" aria-hidden="true">diamond</span>
        <h1 className="font-headline-lg text-headline-lg text-on-surface mb-3">Product Not Found</h1>
        <p className="error font-body-lg text-body-lg text-on-surface-variant mb-8">
          This piece is no longer available or the link may be incorrect.
        </p>
        <Link
          to="/shop"
          className="inline-block px-10 py-4 bg-on-background text-white font-label-caps text-label-caps tracking-widest hover:bg-primary transition-colors"
        >
          EXPLORE THE SHOP
        </Link>
      </div>
    )
  if (loadError)
    return (
      <div className="max-w-md mx-auto px-margin-mobile md:px-margin-desktop py-section-gap text-center">
        <span className="material-symbols-outlined text-primary text-[40px] mb-4" aria-hidden="true">error</span>
        <p role="alert" className="error font-body-lg text-body-lg text-on-surface-variant mb-6">
          We couldn't load this piece right now. Please try again.
        </p>
        <button
          type="button"
          className="bg-primary text-on-primary py-3 px-8 font-label-caps tracking-widest hover:bg-primary/90 transition-all duration-300"
          onClick={() => setReloadNonce((n) => n + 1)}
        >
          Try again
        </button>
      </div>
    )
  if (!product) return <p>Loading…</p>

  const variant: VariantDto | undefined =
    product.variants.find((v) => v.sku === selectedSku) ?? product.variants[0]
  const selectedImage = product.images[selectedImageIndex] ?? product.images[0]
  const editorialImage =
    product.images.find((im) => !/\.(mp4|webm|mov)$/i.test(im.url)) ??
    (selectedImage && !/\.(mp4|webm|mov)$/i.test(selectedImage.url) ? selectedImage : undefined)
  const collectionBadge = product.collections[0]?.name ?? 'Rare Collection'

  const buildGuestMeta = (v: VariantDto) => ({
    productName: product.name,
    productSlug: product.slug,
    variantLabel: v.label,
    sku: v.sku,
    unitMrp: v.mrp,
    unitSellingPrice: v.sellingPrice,
    stockQty: v.stockQty,
    inStock: !v.soldOut,
  })

  const handleAddToCart = async () => {
    if (!variant) return
    setAddToCartError(null)
    setAddedNotice(false)
    const added = user ? await add(variant.id, 1) : await add(variant.id, 1, buildGuestMeta(variant))
    if (added) {
      setAddedNotice(true)
    } else {
      setAddToCartError(ADD_TO_CART_ERROR_MESSAGE)
    }
  }

  const handleBuyNow = async () => {
    if (!variant) return
    setAddToCartError(null)
    const added = user ? await add(variant.id, 1) : await add(variant.id, 1, buildGuestMeta(variant))
    if (!added) {
      setAddToCartError(ADD_TO_CART_ERROR_MESSAGE)
      return
    }
    navigate('/checkout')
  }

  const handleSubmitReview = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!reviewableItem) return
    setSubmittingReview(true)
    setReviewError(null)
    try {
      await createReview({
        productId: reviewableItem.productId,
        orderId: reviewableItem.orderId,
        rating: reviewRating,
        title: reviewTitle.trim() || undefined,
        body: reviewBody.trim() || undefined,
      })
      setReviewableItem(null)
      setReviewRating(MAX_RATING)
      setReviewTitle('')
      setReviewBody('')
      refreshReviews(reviewableItem.productSlug)
    } catch (e) {
      if (e instanceof ApiClientError) setReviewError(e.message)
      else setReviewError('Could not submit your review. Please try again.')
    } finally {
      setSubmittingReview(false)
    }
  }

  return (
    <article className="product-detail bg-background text-on-background">
      {/* Breadcrumbs */}
      <nav className="px-margin-mobile md:px-margin-desktop pt-32 mb-8">
        <div className="flex items-center gap-2 font-label-caps text-[10px] text-outline uppercase tracking-widest">
          <Link to="/" className="hover:text-primary">Home</Link>
          <span className="material-symbols-outlined text-[14px]" aria-hidden="true">chevron_right</span>
          <Link to="/shop" className="hover:text-primary">Collections</Link>
          <span className="material-symbols-outlined text-[14px]" aria-hidden="true">chevron_right</span>
          <span className="text-on-surface">{product.name}</span>
        </div>
      </nav>

      {/* Hero: gallery + info */}
      <section className="grid grid-cols-1 md:grid-cols-12 gap-gutter px-margin-mobile md:px-margin-desktop mb-section-gap">
        <div className="product-gallery md:col-span-7 grid grid-cols-1 md:grid-cols-6 gap-4">
          <div className="product-thumbs md:col-span-1 flex md:flex-col gap-4 order-2 md:order-1">
            {product.images.map((img, index) => {
              const isVid = /\.(mp4|webm|mov)$/i.test(img.url)
              return (
                <button
                  key={img.url}
                  type="button"
                  className={`relative aspect-[4/5] bg-surface-container overflow-hidden group ${
                    index === selectedImageIndex ? 'thumbnail-active' : ''
                  }`}
                  onClick={() => setSelectedImageIndex(index)}
                >
                  {isVid ? (
                    <>
                      <video className="w-full h-full object-cover" src={img.url} muted playsInline preload="metadata" />
                      <span className="material-symbols-outlined absolute inset-0 m-auto w-fit h-fit text-white text-2xl drop-shadow" aria-hidden="true">play_circle</span>
                    </>
                  ) : (
                    <img className="w-full h-full object-cover object-bottom" src={img.url} alt={product.name} width={64} height={64} />
                  )}
                </button>
              )
            })}
          </div>
          <div className="product-hero md:col-span-5 aspect-[4/5] bg-surface-container-low overflow-hidden order-1 md:order-2 shadow-sm">
            {selectedImage &&
              (/\.(mp4|webm|mov)$/i.test(selectedImage.url) ? (
                <video
                  className="w-full h-full object-cover"
                  src={selectedImage.url}
                  autoPlay
                  muted
                  loop
                  playsInline
                  preload="auto"
                />
              ) : (
                <img className="w-full h-full object-cover object-bottom" src={selectedImage.url} alt={product.name} />
              ))}
          </div>
        </div>

        <div className="product-info md:col-span-5 flex flex-col justify-center">
          <div className="mb-4">
            <span className="inline-block px-3 py-1 border border-primary-container text-primary font-label-caps text-[10px] tracking-widest mb-4 uppercase">
              {collectionBadge}
            </span>
            <h1 className="font-headline-lg text-headline-lg mb-2">{product.name}</h1>
            <Rating value={product.avgRating} count={product.reviewCount} />
            {product.certificationLabel && (
              <p className="cert-badge font-label-caps text-primary mt-2">✓ {product.certificationLabel}</p>
            )}

            {variant && (
              <div className="product-price flex items-center gap-4 mt-4">
                <p className="price-selling font-headline-md text-headline-md text-primary">
                  {formatInr(variant.sellingPrice)}
                </p>
                {hasDiscount(variant.discountPercent) && (
                  <>
                    <span className="price-mrp text-outline line-through text-body-md italic">
                      {formatInr(variant.mrp)}
                    </span>
                    <span className="price-off text-primary font-label-caps">{variant.discountPercent}% OFF</span>
                  </>
                )}
              </div>
            )}
          </div>

          <div className="space-y-6 mb-10">
            {product.description && (
              <p className="product-description text-body-lg text-on-surface-variant font-body-lg">
                {product.description}
              </p>
            )}

            <div className="space-y-3">
              <h4 className="font-label-caps text-label-caps text-primary tracking-widest">ENERGY BENEFITS</h4>
              <ul className="space-y-2">
                {ENERGY_BENEFITS.map((benefit) => (
                  <li key={benefit.label} className="flex items-center gap-3 text-body-md text-secondary">
                    <span className="material-symbols-outlined text-primary text-[18px]" aria-hidden="true">{benefit.icon}</span>
                    {benefit.label}
                  </li>
                ))}
              </ul>
            </div>

            {product.variants.length > 1 && (
              <label className="block">
                <span className="font-label-caps text-label-caps text-primary tracking-widest">Variant</span>{' '}
                <select
                  value={selectedSku ?? ''}
                  onChange={(e) => setSelectedSku(e.target.value)}
                  className="mt-2 w-full border border-outline-variant bg-transparent text-body-md py-2 px-3"
                >
                  {product.variants.map((v) => (
                    <option key={v.sku} value={v.sku}>
                      {v.label}{v.soldOut ? ' — Sold Out' : ''}
                    </option>
                  ))}
                </select>
              </label>
            )}
          </div>

          <div className="product-actions grid grid-cols-1 gap-4">
            {addToCartError && (
              <p className="error" role="alert">
                {addToCartError}
              </p>
            )}
            {addedNotice && (
              <div
                role="status"
                className="flex items-center justify-between gap-4 rounded-lg border border-emerald-accent/40 bg-emerald-accent/10 px-4 py-3 text-sm text-on-surface"
              >
                <span>Added to your cart.</span>
                <Link to="/cart" className="font-label-caps text-label-caps text-primary underline underline-offset-4">
                  View Cart
                </Link>
              </div>
            )}
            <button
              type="button"
              className="add-to-cart w-full bg-primary text-on-primary py-5 font-label-caps tracking-widest hover:bg-primary/90 transition-all duration-300 shadow-lg active:scale-[0.98] disabled:opacity-50 disabled:cursor-not-allowed"
              disabled={!variant || variant.soldOut}
              onClick={handleAddToCart}
            >
              Add to Cart
            </button>
            <button
              type="button"
              className="buy-now w-full border border-primary-container text-primary py-5 font-label-caps tracking-widest hover:bg-primary-container/10 transition-all duration-300 flex items-center justify-center gap-2 active:scale-[0.98] disabled:opacity-50 disabled:cursor-not-allowed"
              disabled={!variant || variant.soldOut}
              onClick={handleBuyNow}
            >
              <span className="material-symbols-outlined" aria-hidden="true">auto_awesome</span>
              Buy Now
            </button>
          </div>

          <div className="mt-8 flex items-center gap-6 border-t border-outline-variant/30 pt-8">
            {TRUST_ROW.map((item) => (
              <div className="text-center" key={item.label}>
                <span className="material-symbols-outlined text-outline text-[32px] mb-1" aria-hidden="true">{item.icon}</span>
                <p className="text-[10px] font-label-caps text-outline">{item.label}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* The Soul of the Stone */}
      <section className="bg-surface-container-low py-section-gap relative overflow-hidden">
        <div className="max-w-7xl mx-auto px-margin-mobile md:px-margin-desktop grid grid-cols-1 md:grid-cols-2 gap-20 items-center">
          <div className="order-2 md:order-1">
            <span className="font-label-caps text-label-caps text-primary tracking-[0.3em] block mb-6">
              THE SOUL OF THE STONE
            </span>
            <h2 className="font-display-lg text-display-lg mb-8">{product.name}: A Vessel for Intention</h2>
            <div className="space-y-8">
              <div>
                <h3 className="font-headline-md text-headline-md mb-2 text-primary">Origin &amp; Rarity</h3>
                <p className="text-body-lg text-on-surface-variant">
                  {product.description ?? 'Hand-selected for its clarity and quiet strength, this stone is drawn from the earth with reverence.'}
                </p>
              </div>
              <div className="bg-pearl-white p-8 border-l-4 border-primary-container shadow-sm">
                <h4 className="font-label-caps text-label-caps text-primary mb-4 italic">
                  INTENTION SETTING RITUAL
                </h4>
                <p className="text-body-md italic text-on-surface-variant">
                  Hold your stone in both hands, breathe deeply, and speak your intention aloud before wearing.
                </p>
              </div>
            </div>
          </div>
          <div className="order-1 md:order-2 aspect-[4/5] shadow-2xl relative bg-surface-container overflow-hidden">
            {editorialImage && (
              <img className="w-full h-full object-cover object-bottom" src={editorialImage.url} alt={product.name} />
            )}
            {product.certificationLabel && (
              <div className="absolute bottom-4 left-4 bg-primary-container text-on-primary-container px-6 py-4 shadow-lg hidden md:block">
                <p className="font-display-lg text-display-lg">AA+</p>
                <p className="font-label-caps text-label-caps tracking-widest">CERTIFIED GRADE</p>
              </div>
            )}
          </div>
        </div>
      </section>

      {/* Technical Specifications accordion */}
      <section className="max-w-4xl mx-auto px-margin-mobile md:px-margin-desktop my-section-gap">
        <h2 className="font-headline-lg text-headline-lg text-center mb-12">Technical Specifications</h2>
        <div className="divide-y divide-outline-variant/30">
          <details className="group py-6" open>
            <summary className="flex justify-between items-center cursor-pointer list-none">
              <span className="font-label-caps text-label-caps tracking-widest text-primary">MATERIALS</span>
              <span className="material-symbols-outlined transition-transform duration-300 group-open:rotate-180" aria-hidden="true">
                expand_more
              </span>
            </summary>
            <div className="pt-6 text-body-md text-on-surface-variant leading-relaxed">
              {product.certificationLabel
                ? `${product.certificationLabel} — natural gemstone selected and inspected for authenticity, colour, and quality before dispatch. Natural inclusions and slight variations are inherent to genuine earth stones.`
                : 'Natural gemstone, ethically sourced. Natural inclusions and slight variations are inherent to genuine earth stones.'}
            </div>
          </details>
          <details className="group py-6">
            <summary className="flex justify-between items-center cursor-pointer list-none">
              <span className="font-label-caps text-label-caps tracking-widest text-primary">SIZING &amp; FIT</span>
              <span className="material-symbols-outlined transition-transform duration-300 group-open:rotate-180" aria-hidden="true">
                expand_more
              </span>
            </summary>
            <div className="pt-6 text-body-md text-on-surface-variant">
              {product.variants.length > 1
                ? `Available in ${product.variants.length} options — see the variant selector above for details.`
                : `Available in one standard size (${product.variants[0]?.label ?? 'Standard'}).`}
            </div>
          </details>
          <details className="group py-6">
            <summary className="flex justify-between items-center cursor-pointer list-none">
              <span className="font-label-caps text-label-caps tracking-widest text-primary">
                CARE INSTRUCTIONS
              </span>
              <span className="material-symbols-outlined transition-transform duration-300 group-open:rotate-180" aria-hidden="true">
                expand_more
              </span>
            </summary>
            <div className="pt-6 text-body-md text-on-surface-variant leading-relaxed">
              Keep away from direct sunlight and harsh chemicals. Cleanse gently with a soft, dry cloth.
            </div>
          </details>
        </div>
      </section>

      {/* Complete the Ritual: related products */}
      {product.related.length > 0 && (
        <section className="rail bg-surface-container-highest py-section-gap">
          <div className="max-w-7xl mx-auto px-margin-mobile md:px-margin-desktop">
            <div className="text-center mb-16">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">
                HARMONIZE YOUR FIELD
              </span>
              <h2 className="font-headline-lg text-headline-lg mt-4">Complete the Ritual</h2>
            </div>
            <div className="product-grid grid grid-cols-1 md:grid-cols-3 gap-gutter">
              {product.related.map((p) => <ProductCard key={p.id} product={p} />)}
            </div>
          </div>
        </section>
      )}

      {/* Soulstar Echoes: real reviews only — hidden when empty and no review can be posted */}
      {(reviewableItem !== null || (reviews !== null && reviews.length > 0)) && (
      <section className="max-w-7xl mx-auto px-margin-mobile md:px-margin-desktop py-section-gap">
        <div className="flex flex-col md:flex-row justify-between items-end mb-16 gap-6">
          <div>
            <h2 className="font-display-lg text-display-lg">Soulstar Echoes</h2>
            <p className="text-body-lg text-secondary mt-2">
              Reflections from the Avana community.
            </p>
          </div>
          {product.reviewCount > 0 && (
            <div className="flex items-center gap-4 border-b border-primary-container pb-2">
              <span className="font-headline-lg text-headline-lg text-primary">{product.avgRating}</span>
              <span className="text-outline font-label-caps">{product.reviewCount} REVIEWS</span>
            </div>
          )}
        </div>

        {reviewableItem && (
          <form
            onSubmit={handleSubmitReview}
            className="bg-surface-container-low p-8 mb-12 space-y-4"
            aria-label="Write a review"
          >
            <h3 className="font-headline-md text-headline-md text-primary">Share your echo</h3>
            <label className="block">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">Rating</span>{' '}
              <select
                value={reviewRating}
                onChange={(e) => setReviewRating(Number(e.target.value))}
                className="mt-2 w-full border border-outline-variant bg-transparent text-body-md py-2 px-3"
              >
                {Array.from({ length: MAX_RATING - MIN_RATING + 1 }, (_, i) => MIN_RATING + i).map((n) => (
                  <option key={n} value={n}>
                    {n} star{n === 1 ? '' : 's'}
                  </option>
                ))}
              </select>
            </label>
            <label className="block">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">
                Title (optional)
              </span>{' '}
              <input
                type="text"
                value={reviewTitle}
                onChange={(e) => setReviewTitle(e.target.value)}
                maxLength={160}
                className="mt-2 w-full border border-outline-variant bg-transparent text-body-md py-2 px-3"
              />
            </label>
            <label className="block">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">
                Your reflection (optional)
              </span>{' '}
              <textarea
                value={reviewBody}
                onChange={(e) => setReviewBody(e.target.value)}
                maxLength={2000}
                rows={4}
                className="mt-2 w-full border border-outline-variant bg-transparent text-body-md py-2 px-3"
              />
            </label>
            {reviewError && (
              <p className="error" role="alert">
                {reviewError}
              </p>
            )}
            <button
              type="submit"
              className="bg-primary text-on-primary py-3 px-8 font-label-caps tracking-widest hover:bg-primary/90 transition-all duration-300 disabled:opacity-50"
              disabled={submittingReview}
            >
              {submittingReview ? 'Submitting…' : 'Submit Review'}
            </button>
          </form>
        )}

        {reviews && reviews.length > 0 && (
          <ul className="space-y-8">
            {reviews.map((review) => (
              <li key={review.id} className="bg-surface-container-low p-8">
                <div className="flex items-center justify-between mb-3">
                  <Rating value={review.rating} count={1} />
                  <span className="text-body-md text-outline">{formatReviewDate(review.createdAt)}</span>
                </div>
                {review.title && (
                  <h4 className="font-headline-md text-headline-md mb-2">{review.title}</h4>
                )}
                {review.body && <p className="text-body-lg text-on-surface-variant">{review.body}</p>}
              </li>
            ))}
          </ul>
        )}
      </section>
      )}

      {addedNotice && (
        <div
          aria-live="polite"
          className="fixed bottom-4 left-4 right-4 sm:left-auto sm:right-6 sm:max-w-sm z-50 flex items-center justify-between gap-4 rounded-xl bg-on-background text-white px-5 py-4 shadow-xl"
        >
          <span className="font-body-md text-sm">Added {product.name} to cart.</span>
          <div className="flex items-center gap-3 shrink-0">
            <Link to="/cart" className="font-label-caps text-label-caps text-primary-fixed underline underline-offset-4">
              View Cart
            </Link>
            <button
              type="button"
              onClick={() => setAddedNotice(false)}
              aria-label="Dismiss notification"
              className="text-white/70 hover:text-white"
            >
              ×
            </button>
          </div>
        </div>
      )}
    </article>
  )
}
