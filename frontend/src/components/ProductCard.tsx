import { Link } from 'react-router-dom'
import type { ProductSummary } from '../api/catalog'
import { formatInr, hasDiscount } from '../lib/format'
import { Rating } from './Rating'

export function ProductCard({ product }: { product: ProductSummary }) {
  const discounted = hasDiscount(product.discountPercent)
  return (
    <Link to={`/products/${product.slug}`} className="product-card group flex flex-col">
      <div className="relative aspect-[4/5] overflow-hidden bg-surface-container-low rounded-lg mb-4 hover-gold-grow">
        {product.imageUrl && (
          <img
            className="object-cover object-bottom w-full h-full transition-transform duration-700 group-hover:scale-105"
            src={product.imageUrl}
            alt={product.name}
            loading="lazy"
          />
        )}
        <div className="energy-overlay absolute inset-0 pointer-events-none" />
        {product.soldOut ? (
          <div className="absolute top-3 left-3 bg-white/90 backdrop-blur px-2 py-1 rounded-sm shadow-sm">
            <span className="text-[10px] font-bold text-primary uppercase tracking-widest">
              Sold Out
            </span>
          </div>
        ) : (
          product.sellingFast && (
            <div className="absolute top-3 left-3 bg-white/90 backdrop-blur px-2 py-1 rounded-sm shadow-sm">
              <span className="text-[10px] font-bold text-primary uppercase tracking-widest">
                Selling Fast
              </span>
            </div>
          )
        )}
      </div>
      <h3 className="font-headline-md text-lg text-on-surface mb-1">{product.name}</h3>
      <p className="text-body-md mb-2">
        <span className="text-primary font-bold">{formatInr(product.sellingPrice)}</span>
        {discounted && (
          <>
            {' '}
            <span className="line-through text-on-surface-variant text-sm">
              {formatInr(product.mrp)}
            </span>{' '}
            <span className="text-xs font-bold text-primary">{product.discountPercent}% OFF</span>
          </>
        )}
      </p>
      <Rating value={product.avgRating} count={product.reviewCount} />
    </Link>
  )
}
