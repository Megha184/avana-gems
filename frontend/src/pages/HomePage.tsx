import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  listCollections,
  listProducts,
  type CollectionDto,
  type CollectionType,
  type ProductSummary,
} from '../api/catalog'
import { ProductCard } from '../components/ProductCard'

const RAIL_ORDER: { type: CollectionType; heading: string }[] = [
  { type: 'STONE', heading: 'Shop by Stone' },
  { type: 'PURPOSE', heading: 'Shop by Purpose' },
  { type: 'ZODIAC', heading: 'Shop by Zodiac' },
]
const RAIL_SIZE = 4

interface Rail {
  heading: string
  slug: string
  collectionName: string
  products: ProductSummary[]
}

export function HomePage() {
  const [rails, setRails] = useState<Rail[]>([])
  const [bestSellers, setBestSellers] = useState<ProductSummary[]>([])

  useEffect(() => {
    listCollections().then(async (collections: CollectionDto[]) => {
      const built: Rail[] = []
      for (const { type, heading } of RAIL_ORDER) {
        const first = collections
          .filter((c) => c.collectionType === type)
          .sort((a, b) => a.sortOrder - b.sortOrder)[0]
        if (!first) continue
        const page = await listProducts({ collection: first.slug, size: RAIL_SIZE })
        built.push({ heading, slug: first.slug, collectionName: first.name, products: page.content })
      }
      setRails(built)
    })
    listProducts({ sort: 'rating', size: RAIL_SIZE }).then((p) => setBestSellers(p.content))
  }, [])

  return (
    <div className="home">
      <section className="hero">
        <h1>Natural, Lab-Certified Crystals</h1>
        <p>Hand-picked for love, calm, and everyday energy.</p>
        <Link to="/shop" className="hero-cta">Shop All</Link>
      </section>

      {rails.map((rail) => (
        <section key={rail.heading} className="rail">
          <div className="rail-header">
            <h2>{rail.heading}</h2>
            <Link to={`/collections/${rail.slug}`}>View {rail.collectionName} →</Link>
          </div>
          <div className="product-grid">
            {rail.products.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>
        </section>
      ))}

      {bestSellers.length > 0 && (
        <section className="rail">
          <h2>Best Sellers</h2>
          <div className="product-grid">
            {bestSellers.map((p) => <ProductCard key={p.id} product={p} />)}
          </div>
        </section>
      )}
    </div>
  )
}
