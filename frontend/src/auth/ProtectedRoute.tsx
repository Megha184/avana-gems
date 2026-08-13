import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from './AuthContext'
import type { ReactNode } from 'react'

export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth()
  const location = useLocation()
  if (loading) return <p>Loading…</p>
  if (!user) {
    // Preserve where the user was headed so LoginPage can bounce them back.
    const redirect = `${location.pathname}${location.search}`
    return <Navigate to={`/login?redirect=${redirect}`} replace />
  }
  return <>{children}</>
}
