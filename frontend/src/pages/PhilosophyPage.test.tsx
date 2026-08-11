// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { PhilosophyPage } from './PhilosophyPage'

afterEach(cleanup)

function renderPage() {
  return render(
    <MemoryRouter>
      <PhilosophyPage />
    </MemoryRouter>,
  )
}

describe('PhilosophyPage', () => {
  it('renders the hero heading', () => {
    renderPage()
    expect(screen.getByRole('heading', { name: /from earth to soul/i })).toBeInTheDocument()
  })

  it('renders all four process-stage headings', () => {
    renderPage()
    expect(screen.getByRole('heading', { name: 'Ethical Sourcing' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Sacred Cleansing' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Divine Design' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Soul Blessing' })).toBeInTheDocument()
  })

  it('renders the Conscious Luxury section', () => {
    renderPage()
    expect(screen.getByRole('heading', { name: /conscious luxury/i })).toBeInTheDocument()
  })

  it('links the intention tiles to /shop', () => {
    renderPage()
    const links = screen.getAllByRole('link', { name: /clarity|healing|power|vitality/i })
    expect(links.length).toBeGreaterThan(0)
    links.forEach((link) => expect(link).toHaveAttribute('href', '/shop'))
  })
})
