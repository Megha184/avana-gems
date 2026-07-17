import { Link } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

export function StoreHeader() {
  const { user, logout } = useAuth()
  return (
    <header className="store-header">
      <Link to="/" className="brand"><strong>Avna Gems</strong></Link>
      <nav>
        <Link to="/shop">Shop</Link>
        {user ? (
          <>
            <span>Hi, {user.name}</span>{' '}
            <button onClick={logout}>Sign out</button>
          </>
        ) : (
          <>
            <Link to="/login">Login</Link>
            <Link to="/register">Register</Link>
          </>
        )}
      </nav>
    </header>
  )
}
