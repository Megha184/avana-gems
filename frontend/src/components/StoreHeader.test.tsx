// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { StoreHeader } from './StoreHeader'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'

vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))
vi.mock('../cart/CartContext', () => ({ useCart: vi.fn() }))

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

function mockAuth(user: { id: number; name: string; email: string; role: 'CUSTOMER' | 'ADMIN' } | null) {
  vi.mocked(useAuth).mockReturnValue({
    user,
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  })
}

function mockCart(itemCount: number) {
  vi.mocked(useCart).mockReturnValue({
    cart: null,
    itemCount,
    loading: false,
    refresh: vi.fn(),
    add: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
  })
}

function renderHeader() {
  render(
    <MemoryRouter>
      <StoreHeader />
    </MemoryRouter>,
  )
}

describe('StoreHeader', () => {
  it('renders the brand', () => {
    mockAuth(null)
    mockCart(0)
    renderHeader()
    expect(screen.getByText('AVANA GEMS')).toBeInTheDocument()
  })

  it('links Our Philosophy to /philosophy and Collections to /shop', () => {
    mockAuth(null)
    mockCart(0)
    renderHeader()
    expect(screen.getByRole('link', { name: 'Our Philosophy' })).toHaveAttribute('href', '/philosophy')
    expect(screen.getByRole('link', { name: 'Collections' })).toHaveAttribute('href', '/shop')
  })

  it('links the cart action to /cart', () => {
    mockAuth(null)
    mockCart(0)
    renderHeader()
    const cartLinks = screen.getAllByRole('link').filter((link) => link.getAttribute('href') === '/cart')
    expect(cartLinks).toHaveLength(1)
  })

  it('shows Sign In and no Orders link when logged out', () => {
    mockAuth(null)
    mockCart(0)
    renderHeader()
    expect(screen.getByRole('link', { name: 'Sign In' })).toHaveAttribute('href', '/login')
    expect(screen.queryByRole('link', { name: 'Orders' })).not.toBeInTheDocument()
  })

  it('shows Orders link when authenticated, and no Sign In link', () => {
    mockAuth({ id: 1, name: 'Jane', email: 'jane@example.com', role: 'CUSTOMER' })
    mockCart(0)
    renderHeader()
    expect(screen.getByRole('link', { name: 'Orders' })).toHaveAttribute('href', '/orders')
    expect(screen.queryByRole('link', { name: 'Sign In' })).not.toBeInTheDocument()
  })

  it('shows the cart item count badge when itemCount > 0', () => {
    mockAuth(null)
    mockCart(3)
    renderHeader()
    expect(screen.getByText('3')).toBeInTheDocument()
  })

  it('hides the cart badge when itemCount is 0', () => {
    mockAuth(null)
    mockCart(0)
    renderHeader()
    expect(screen.queryByText('0')).not.toBeInTheDocument()
  })
})
