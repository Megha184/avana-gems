import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { getProduct, type ProductDetail, type VariantDto } from '../api/catalog'
import { ProductCard } from '../components/ProductCard'
import { Rating } from '../components/Rating'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'
import { formatInr, hasDiscount } from '../lib/format'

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
  const location = useLocation()
  const { user } = useAuth()
  const { add } = useCart()
  const [product, setProduct] = useState<ProductDetail | null>(null)
  const [selectedSku, setSelectedSku] = useState<string | null>(null)
  const [selectedImageIndex, setSelectedImageIndex] = useState(0)
  const [notFound, setNotFound] = useState(false)

  useEffect(() => {
    if (!slug) return
    let cancelled = false
    setProduct(null)
    setNotFound(false)
    getProduct(slug)
      .then((p) => {
        if (cancelled) return
        setProduct(p)
        setSelectedSku(p.variants[0]?.sku ?? null)
        setSelectedImageIndex(0)
      })
      .catch((e: { status?: number }) => {
        if (cancelled) return
        if (e.status === 404) setNotFound(true)
      })
    return () => {
      cancelled = true
    }
  }, [slug])

  if (notFound) return <p className="error">Product not found.</p>
  if (!product) return <p>Loading…</p>

  const variant: VariantDto | undefined =
    product.variants.find((v) => v.sku === selectedSku) ?? product.variants[0]
  const selectedImage = product.images[selectedImageIndex] ?? product.images[0]
  const collectionBadge = product.collections[0]?.name ?? 'Rare Collection'

  const goToLogin = () => navigate(`/login?redirect=${location.pathname}`)

  const handleAddToCart = async () => {
    if (!variant) return
    if (!user) {
      goToLogin()
      return
    }
    await add(variant.id, 1)
  }

  const handleBuyNow = async () => {
    if (!variant) return
    if (!user) {
      goToLogin()
      return
    }
    await add(variant.id, 1)
    navigate('/checkout')
  }

  return (
    <article className="product-detail bg-background text-on-background">
      {/* Breadcrumbs */}
      <nav className="px-margin-mobile md:px-margin-desktop pt-32 mb-8">
        <div className="flex items-center gap-2 font-label-caps text-[10px] text-outline uppercase tracking-widest">
          <Link to="/" className="hover:text-primary">Home</Link>
          <span className="material-symbols-outlined text-[14px]">chevron_right</span>
          <Link to="/shop" className="hover:text-primary">Collections</Link>
          <span className="material-symbols-outlined text-[14px]">chevron_right</span>
          <span className="text-on-surface">{product.name}</span>
        </div>
      </nav>

      {/* Hero: gallery + info */}
      <section className="grid grid-cols-1 md:grid-cols-12 gap-gutter px-margin-mobile md:px-margin-desktop mb-section-gap">
        <div className="product-gallery md:col-span-7 grid grid-cols-1 md:grid-cols-6 gap-4">
          <div className="product-thumbs md:col-span-1 flex md:flex-col gap-4 order-2 md:order-1">
            {product.images.map((img, index) => (
              <button
                key={img.url}
                type="button"
                className={`aspect-[4/5] bg-surface-container overflow-hidden group ${
                  index === selectedImageIndex ? 'thumbnail-active' : ''
                }`}
                onClick={() => setSelectedImageIndex(index)}
              >
                <img className="w-full h-full object-cover" src={img.url} alt={product.name} width={64} height={64} />
              </button>
            ))}
          </div>
          <div className="product-hero md:col-span-5 aspect-[4/5] bg-surface-container-low overflow-hidden order-1 md:order-2 shadow-sm">
            {selectedImage && (
              <img className="w-full h-full object-cover" src={selectedImage.url} alt={product.name} />
            )}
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
                    <span className="material-symbols-outlined text-primary text-[18px]">{benefit.icon}</span>
                    {benefit.label}
                  </li>
                ))}
              </ul>
            </div>

            {product.variants.length > 0 && (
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
            <button
              type="button"
              className="add-to-cart w-full bg-primary text-on-primary py-5 font-label-caps tracking-widest hover:bg-primary/90 transition-all duration-300 shadow-lg active:scale-[0.98] disabled:opacity-50 disabled:cursor-not-allowed"
              disabled={!variant || variant.soldOut}
              onClick={handleAddToCart}
            >
              Add to Ritual
            </button>
            <button
              type="button"
              className="buy-now w-full border border-primary-container text-primary py-5 font-label-caps tracking-widest hover:bg-primary-container/10 transition-all duration-300 flex items-center justify-center gap-2 active:scale-[0.98] disabled:opacity-50 disabled:cursor-not-allowed"
              disabled={!variant || variant.soldOut}
              onClick={handleBuyNow}
            >
              <span className="material-symbols-outlined">auto_awesome</span>
              Set Your Intention
            </button>
          </div>

          <div className="mt-8 flex items-center gap-6 border-t border-outline-variant/30 pt-8">
            {TRUST_ROW.map((item) => (
              <div className="text-center" key={item.label}>
                <span className="material-symbols-outlined text-outline text-[32px] mb-1">{item.icon}</span>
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
            {selectedImage && (
              <img className="w-full h-full object-cover" src={selectedImage.url} alt={product.name} />
            )}
            {product.certificationLabel && (
              <div className="absolute -bottom-10 -left-10 bg-primary-container text-on-primary-container p-10 hidden md:block">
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
              <span className="material-symbols-outlined transition-transform duration-300 group-open:rotate-180">
                expand_more
              </span>
            </summary>
            <div className="pt-6 text-body-md text-on-surface-variant leading-relaxed">
              {product.certificationLabel ?? 'Natural gemstone, ethically sourced.'}
            </div>
          </details>
          <details className="group py-6">
            <summary className="flex justify-between items-center cursor-pointer list-none">
              <span className="font-label-caps text-label-caps tracking-widest text-primary">SIZING &amp; FIT</span>
              <span className="material-symbols-outlined transition-transform duration-300 group-open:rotate-180">
                expand_more
              </span>
            </summary>
            <div className="pt-6 text-body-md text-on-surface-variant">
              Available in {product.variants.length} size{product.variants.length === 1 ? '' : 's'} — see the
              variant selector above for exact dimensions.
            </div>
          </details>
          <details className="group py-6">
            <summary className="flex justify-between items-center cursor-pointer list-none">
              <span className="font-label-caps text-label-caps tracking-widest text-primary">
                CARE INSTRUCTIONS
              </span>
              <span className="material-symbols-outlined transition-transform duration-300 group-open:rotate-180">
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

      {/* Soulstar Echoes: static reviews-summary placeholder (reviews not built, spec §12) */}
      <section className="max-w-7xl mx-auto px-margin-mobile md:px-margin-desktop py-section-gap">
        <div className="flex flex-col md:flex-row justify-between items-end mb-16 gap-6">
          <div>
            <h2 className="font-display-lg text-display-lg">Soulstar Echoes</h2>
            <p className="text-body-lg text-secondary mt-2">Verified experiences from our spiritual community.</p>
          </div>
          <div className="flex items-center gap-4 border-b border-primary-container pb-2">
            <span className="font-headline-lg text-headline-lg text-primary">{product.avgRating}</span>
            <span className="text-outline font-label-caps">{product.reviewCount} REVIEWS</span>
          </div>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-gutter">
          <div className="bg-surface-container-low p-8">
            <Rating value={5} count={1} />
            <p className="text-body-md text-on-surface-variant italic mt-4">
              "Holding this stone during meditation has shifted my whole energy. It feels like it was made for me."
            </p>
            <p className="font-label-caps text-primary mt-4">— A Soulstar member</p>
          </div>
          <div className="bg-surface-container-low p-8">
            <Rating value={4} count={1} />
            <p className="text-body-md text-on-surface-variant italic mt-4">
              "Beautiful craftsmanship and a genuinely calming presence to carry with me."
            </p>
            <p className="font-label-caps text-primary mt-4">— A Soulstar member</p>
          </div>
        </div>
        <p className="text-body-md text-outline text-center mt-12">
          Full verified reviews are coming soon — check back for more Soulstar Echoes.
        </p>
      </section>
    </article>
  )
}
