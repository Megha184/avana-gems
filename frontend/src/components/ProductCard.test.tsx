// @vitest-environment jsdom
import '@testing-library/jest-dom'
import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { ProductCard } from './ProductCard'
import type { ProductSummary } from '../api/catalog'

const base: ProductSummary = {
  id: 1, name: 'Rose Quartz Bracelet', slug: 'rose-quartz-bracelet',
  imageUrl: 'rq.jpg', mrp: 1999, sellingPrice: 1499, discountPercent: 25,
  avgRating: 4.5, reviewCount: 12, sellingFast: true, soldOut: false,
}

function renderCard(overrides: Partial<ProductSummary> = {}) {
  render(
    <MemoryRouter>
      <ProductCard product={{ ...base, ...overrides }} />
    </MemoryRouter>,
  )
}

describe('ProductCard', () => {
  it('shows price, struck MRP and discount badge', () => {
    renderCard()
    expect(screen.getByText('₹1,499')).toBeInTheDocument()
    expect(screen.getByText('₹1,999')).toBeInTheDocument()
    expect(screen.getByText('25% OFF')).toBeInTheDocument()
    expect(screen.getByText('Selling Fast')).toBeInTheDocument()
  })

  it('links to the product page', () => {
    renderCard()
    expect(screen.getByRole('link')).toHaveAttribute('href', '/products/rose-quartz-bracelet')
  })

  it('hides discount badge when no discount', () => {
    renderCard({ discountPercent: 0, mrp: 1499 })
    expect(screen.queryByText(/OFF/)).not.toBeInTheDocument()
  })

  it('shows Sold Out and hides Selling Fast when out of stock', () => {
    renderCard({ soldOut: true })
    expect(screen.getByText('Sold Out')).toBeInTheDocument()
    expect(screen.queryByText('Selling Fast')).not.toBeInTheDocument()
  })
})
