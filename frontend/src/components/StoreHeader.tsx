import { Link } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'

const NAV_LINK_CLASS =
  'font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300'
const ICON_BUTTON_CLASS = 'text-primary hover:opacity-70 transition-opacity duration-300 active:scale-95'

export function StoreHeader() {
  const { user, logout } = useAuth()
  const { itemCount } = useCart()

  return (
    <header className="fixed top-0 left-0 w-full z-50 bg-pearl-white/80 backdrop-blur-md glass-effect border-b border-outline-variant/30 shadow-sm flex flex-col items-center py-4 px-margin-mobile md:px-margin-desktop">
      <div className="max-w-7xl w-full flex justify-between items-center">
        <button type="button" className="md:hidden text-primary" aria-label="Open menu">
          <span className="material-symbols-outlined">menu</span>
        </button>

        <nav className="hidden md:flex gap-8" aria-label="Main">
          <Link to="/shop" className="font-label-caps text-label-caps text-primary border-b border-primary pb-1">
            Collections
          </Link>
          <Link to="/philosophy" className={NAV_LINK_CLASS}>
            Our Philosophy
          </Link>
        </nav>

        <Link
          to="/"
          className="font-headline-lg text-headline-lg tracking-widest text-primary uppercase cursor-pointer"
        >
          AVANA GEMS
        </Link>

        <div className="flex gap-6 items-center">
          <button type="button" className={ICON_BUTTON_CLASS} aria-label="Search">
            <span className="material-symbols-outlined">search</span>
          </button>

          <Link to="/cart" className={`${ICON_BUTTON_CLASS} relative`} aria-label="Cart">
            <span className="material-symbols-outlined">shopping_bag</span>
            {itemCount > 0 && (
              <span className="absolute -top-1 -right-1 min-w-[16px] h-4 px-1 flex items-center justify-center bg-primary text-on-primary text-[10px] rounded-full">
                {itemCount}
              </span>
            )}
          </Link>

          {user ? (
            <>
              <Link to="/orders" className={NAV_LINK_CLASS}>
                Orders
              </Link>
              <button type="button" className={NAV_LINK_CLASS} onClick={logout}>
                Sign Out
              </button>
            </>
          ) : (
            <Link to="/login" className={NAV_LINK_CLASS}>
              Sign In
            </Link>
          )}
        </div>
      </div>
    </header>
  )
}
