import { useEffect, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { getProduct, type ProductDetail, type VariantDto } from '../api/catalog'
import { ProductCard } from '../components/ProductCard'
import { Rating } from '../components/Rating'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'
import { formatInr, hasDiscount } from '../lib/format'

export function ProductPage() {
  const { slug } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const { user } = useAuth()
  const { add } = useCart()
  const [product, setProduct] = useState<ProductDetail | null>(null)
  const [selectedSku, setSelectedSku] = useState<string | null>(null)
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
  const mainImage = product.images[0]?.url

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
    <article className="product-detail">
      <div className="product-gallery">
        {mainImage && <img className="product-hero" src={mainImage} alt={product.name} />}
        <div className="product-thumbs">
          {product.images.map((img) => (
            <img key={img.url} src={img.url} alt={product.name} width={64} height={64} />
          ))}
        </div>
      </div>

      <div className="product-info">
        <h1>{product.name}</h1>
        <Rating value={product.avgRating} count={product.reviewCount} />
        {product.certificationLabel && (
          <p className="cert-badge">✓ {product.certificationLabel}</p>
        )}

        {variant && (
          <div className="product-price">
            <span className="price-selling">{formatInr(variant.sellingPrice)}</span>
            {hasDiscount(variant.discountPercent) && (
              <>
                <span className="price-mrp">{formatInr(variant.mrp)}</span>
                <span className="price-off">{variant.discountPercent}% OFF</span>
              </>
            )}
          </div>
        )}

        {product.variants.length > 0 && (
          <label>
            Variant:{' '}
            <select
              value={selectedSku ?? ''}
              onChange={(e) => setSelectedSku(e.target.value)}
            >
              {product.variants.map((v) => (
                <option key={v.sku} value={v.sku}>
                  {v.label}{v.soldOut ? ' — Sold Out' : ''}
                </option>
              ))}
            </select>
          </label>
        )}

        <div className="product-actions">
          <button
            className="add-to-cart"
            disabled={!variant || variant.soldOut}
            onClick={handleAddToCart}
          >
            Add to Cart
          </button>
          <button
            className="buy-now"
            disabled={!variant || variant.soldOut}
            onClick={handleBuyNow}
          >
            Buy Now
          </button>
        </div>

        {product.description && <p className="product-description">{product.description}</p>}
      </div>

      {product.related.length > 0 && (
        <section className="rail">
          <h2>You may also like</h2>
          <div className="product-grid">
            {product.related.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>
        </section>
      )}
    </article>
  )
}
