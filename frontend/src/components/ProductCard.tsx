import { Link } from 'react-router-dom'
import type { ProductSummary } from '../api/catalog'
import { formatInr, hasDiscount } from '../lib/format'
import { Rating } from './Rating'

export function ProductCard({ product }: { product: ProductSummary }) {
  return (
    <Link to={`/products/${product.slug}`} className="product-card">
      <div className="product-card-media">
        {product.imageUrl && <img src={product.imageUrl} alt={product.name} loading="lazy" />}
        {product.soldOut ? (
          <span className="badge badge-soldout">Sold Out</span>
        ) : (
          product.sellingFast && <span className="badge badge-fast">Selling Fast</span>
        )}
      </div>
      <div className="product-card-body">
        <h3 className="product-card-name">{product.name}</h3>
        <Rating value={product.avgRating} count={product.reviewCount} />
        <div className="product-card-price">
          <span className="price-selling">{formatInr(product.sellingPrice)}</span>
          {hasDiscount(product.discountPercent) && (
            <>
              <span className="price-mrp">{formatInr(product.mrp)}</span>
              <span className="price-off">{product.discountPercent}% OFF</span>
            </>
          )}
        </div>
      </div>
    </Link>
  )
}
