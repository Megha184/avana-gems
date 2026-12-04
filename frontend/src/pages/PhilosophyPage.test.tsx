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

  it('links each process stage to its stone guide page, not a collection', () => {
    renderPage()
    expect(screen.getByRole('link', { name: /Ethical Sourcing/i })).toHaveAttribute('href', '/stones/protection')
    expect(screen.getByRole('link', { name: /Sacred Cleansing/i })).toHaveAttribute('href', '/stones/k2-jasper')
    expect(screen.getByRole('link', { name: /Divine Design/i })).toHaveAttribute('href', '/stones/tiger-eye')
    expect(screen.getByRole('link', { name: /Soul Blessing/i })).toHaveAttribute('href', '/stones/rose-quartz')
  })

  it('links to the founder journey page from Meet the Curator', () => {
    renderPage()
    expect(screen.getByRole('link', { name: /Read Her Full Journey/i })).toHaveAttribute('href', '/journey')
  })
})
