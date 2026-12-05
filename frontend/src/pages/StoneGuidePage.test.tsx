// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { StoneGuidePage } from './StoneGuidePage'

afterEach(cleanup)

function renderAt(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/stones/:slug" element={<StoneGuidePage />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('StoneGuidePage', () => {
  it('renders stone info and a link to shop that stone, not a product grid', () => {
    renderAt('/stones/rose-quartz')
    expect(screen.getByRole('heading', { name: 'Rose Quartz' })).toBeInTheDocument()
    expect(screen.getByText(/stone of the heart/i)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /shop this stone/i })).toHaveAttribute(
      'href',
      '/collections/rose-quartz',
    )
  })

  it('renders each of the four philosophy stones', () => {
    for (const slug of ['protection', 'k2-jasper', 'tiger-eye', 'rose-quartz']) {
      const { unmount } = renderAt(`/stones/${slug}`)
      expect(screen.getByRole('link', { name: /shop this stone/i })).toHaveAttribute(
        'href',
        `/collections/${slug}`,
      )
      unmount()
    }
  })

  it('falls back to not-found for an unknown stone slug', () => {
    renderAt('/stones/does-not-exist')
    expect(screen.queryByRole('link', { name: /shop this stone/i })).not.toBeInTheDocument()
  })
})
