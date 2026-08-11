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

  it('renders The Sanctuary column with an Ethics & Sourcing link', () => {
    renderFooter()
    expect(screen.getByText('THE SANCTUARY')).toBeInTheDocument()
    const ethicsLink = screen.getByRole('link', { name: 'Ethics & Sourcing' })
    expect(ethicsLink).toHaveAttribute('href', '#')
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
