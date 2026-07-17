import { Link } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'

export function StoreHeader() {
  const { user, logout } = useAuth()
  const { itemCount } = useCart()
  return (
    <header className="store-header">
      <Link to="/" className="brand"><strong>Avna Gems</strong></Link>
      <nav>
        <Link to="/shop">Shop</Link>
        <Link to="/cart">Cart{itemCount > 0 ? ` (${itemCount})` : ''}</Link>
        {user ? (
          <>
            <Link to="/orders">Orders</Link>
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
