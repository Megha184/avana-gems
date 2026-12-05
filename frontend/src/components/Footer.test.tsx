// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { Footer } from './Footer'

afterEach(cleanup)

function renderFooter() {
  render(
    <MemoryRouter>
      <Footer />
    </MemoryRouter>,
  )
}

describe('Footer', () => {
  it('renders the brand name', () => {
    renderFooter()
    expect(screen.getByText('AVANA GEMS')).toBeInTheDocument()
  })

  it('renders The Sanctuary column with real policy and info links', () => {
    renderFooter()
    expect(screen.getByText('THE SANCTUARY')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ethics & Sourcing' })).toHaveAttribute('href', '/philosophy')
    expect(screen.getByRole('link', { name: 'Shipping & Returns' })).toHaveAttribute('href', '/shipping-returns')
    expect(screen.getByRole('link', { name: 'Privacy Policy' })).toHaveAttribute('href', '/privacy')
    expect(screen.getByRole('link', { name: 'Terms & Conditions' })).toHaveAttribute('href', '/terms')
    expect(screen.getByRole('link', { name: 'Contact Us' })).toHaveAttribute('href', '/contact')
  })

  it('renders a Collections link to /shop', () => {
    renderFooter()
    const links = screen.getAllByRole('link').filter((link) => link.getAttribute('href') === '/shop')
    expect(links.length).toBeGreaterThan(0)
  })

  it('renders the copyright line', () => {
    renderFooter()
    expect(screen.getByText(/© Avana Gems\. Crafted for the Divine Soul\./)).toBeInTheDocument()
  })
})
