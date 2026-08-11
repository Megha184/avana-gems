// @vitest-environment jsdom

import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AdminRoute } from './AdminRoute'
import { AdminLayout } from './AdminLayout'
import { useAuth } from '../auth/AuthContext'
import type { AuthUser } from '../auth/AuthContext'

vi.mock('../auth/AuthContext', () => ({ useAuth: vi.fn() }))

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

function mockAuth(user: AuthUser | null, loading = false) {
  vi.mocked(useAuth).mockReturnValue({
    user,
    loading,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  })
}

function renderAdmin(initialPath = '/admin') {
  render(
    <MemoryRouter initialEntries={[initialPath]}>
      <Routes>
        <Route path="/" element={<p>Storefront Home</p>} />
        <Route path="/login" element={<p>Login Page</p>} />
        <Route
          path="/admin"
          element={
            <AdminRoute>
              <AdminLayout />
            </AdminRoute>
          }
        >
          <Route index element={<p>Admin Index</p>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  )
}

describe('AdminRoute', () => {
  it('redirects unauthenticated users to the login page', () => {
    mockAuth(null)
    renderAdmin()
    expect(screen.getByText('Login Page')).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Admin' })).not.toBeInTheDocument()
  })

  it('redirects authenticated non-admin users to the storefront home without rendering admin content', () => {
    mockAuth({ id: 1, name: 'Jane', email: 'jane@example.com', role: 'CUSTOMER' })
    renderAdmin()
    expect(screen.getByText('Storefront Home')).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Admin' })).not.toBeInTheDocument()
    expect(screen.queryByText('Admin Index')).not.toBeInTheDocument()
  })

  it('renders the admin layout with navigation for ADMIN users', () => {
    mockAuth({ id: 2, name: 'Root', email: 'root@example.com', role: 'ADMIN' })
    renderAdmin()
    expect(screen.getByRole('navigation', { name: 'Admin' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Products' })).toHaveAttribute('href', '/admin/products')
    expect(screen.getByRole('link', { name: 'Inventory' })).toHaveAttribute('href', '/admin/inventory')
    expect(screen.getByRole('link', { name: 'Orders' })).toHaveAttribute('href', '/admin/orders')
    expect(screen.getByRole('link', { name: 'Coupons' })).toHaveAttribute('href', '/admin/coupons')
    expect(screen.getByRole('link', { name: 'Reviews' })).toHaveAttribute('href', '/admin/reviews')
    expect(screen.getByRole('link', { name: 'Content' })).toHaveAttribute('href', '/admin/content')
    expect(screen.getByRole('link', { name: 'Reports' })).toHaveAttribute('href', '/admin/reports')
    expect(screen.getByText('Admin Index')).toBeInTheDocument()
  })

  it('renders a loading state while auth is resolving instead of redirecting', () => {
    mockAuth(null, true)
    renderAdmin()
    expect(screen.getByText('Loading…')).toBeInTheDocument()
    expect(screen.queryByText('Login Page')).not.toBeInTheDocument()
  })
})
