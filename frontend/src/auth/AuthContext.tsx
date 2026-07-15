import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { api, tokenStore } from '../api/client'

export interface AuthUser {
  id: number
  name: string
  email: string
  role: 'CUSTOMER' | 'ADMIN'
}

interface AuthResponse {
  accessToken: string
  refreshToken: string
  user: AuthUser
}

interface AuthContextValue {
  user: AuthUser | null
  loading: boolean
  login: (email: string, password: string) => Promise<void>
  register: (name: string, email: string, phone: string, password: string) => Promise<void>
  logout: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    if (!tokenStore.get()) {
      setLoading(false)
      return
    }
    api<AuthUser>('/api/auth/me')
      .then(setUser)
      .catch(() => tokenStore.clear())
      .finally(() => setLoading(false))
  }, [])

  const applyAuth = (res: AuthResponse) => {
    tokenStore.set({ accessToken: res.accessToken, refreshToken: res.refreshToken })
    setUser(res.user)
  }

  const login = async (email: string, password: string) => {
    applyAuth(await api<AuthResponse>('/api/auth/login', { method: 'POST', body: { email, password } }))
  }

  const register = async (name: string, email: string, phone: string, password: string) => {
    applyAuth(await api<AuthResponse>('/api/auth/register', { method: 'POST', body: { name, email, phone, password } }))
  }

  const logout = () => {
    tokenStore.clear()
    setUser(null)
  }

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
