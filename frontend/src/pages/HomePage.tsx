import { useAuth } from '../auth/AuthContext'

export function HomePage() {
  const { user, logout } = useAuth()
  return (
    <main>
      <h1>Avna Gems</h1>
      <p>Welcome, {user?.name}</p>
      <button onClick={logout}>Sign out</button>
    </main>
  )
}
