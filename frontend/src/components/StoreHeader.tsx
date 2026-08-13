import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'

const NAV_LINK_CLASS =
  'font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300'
const ICON_BUTTON_CLASS = 'text-primary hover:opacity-70 transition-opacity duration-300 active:scale-95'

// Four primary nav items per the design. Chakra Guide and Bespoke do not yet have
// dedicated routes, so they point at the closest existing pages for now.
const NAV_ITEMS = [
  { label: 'Collections', to: '/shop', active: true },
  { label: 'Our Philosophy', to: '/philosophy', active: false },
  { label: 'Chakra Guide', to: '/philosophy', active: false },
  { label: 'Bespoke', to: '/shop', active: false },
]

export function StoreHeader() {
  const { user, logout } = useAuth()
  const { itemCount } = useCart()
  const [menuOpen, setMenuOpen] = useState(false)

  const closeMenu = () => setMenuOpen(false)

  return (
    <header className="fixed top-0 left-0 w-full z-50 bg-pearl-white/80 backdrop-blur-md glass-effect border-b border-outline-variant/30 shadow-sm flex flex-col items-center py-4 px-margin-mobile md:px-margin-desktop">
      <div className="max-w-7xl w-full grid grid-cols-[1fr_auto_1fr] items-center gap-4">
        {/* Left: mobile menu button + desktop nav */}
        <div className="flex items-center justify-start">
          <button
            type="button"
            className="md:hidden text-primary"
            aria-label={menuOpen ? 'Close menu' : 'Open menu'}
            aria-expanded={menuOpen}
            onClick={() => setMenuOpen((open) => !open)}
          >
            <span className="material-symbols-outlined">{menuOpen ? 'close' : 'menu'}</span>
          </button>

          <nav className="hidden md:flex gap-8" aria-label="Main">
            {NAV_ITEMS.map((item) => (
              <Link
                key={item.label}
                to={item.to}
                className={
                  item.active
                    ? 'font-label-caps text-label-caps text-primary border-b border-primary pb-1'
                    : NAV_LINK_CLASS
                }
              >
                {item.label}
              </Link>
            ))}
          </nav>
        </div>

        {/* Center: brand logo, always visually centered regardless of nav width */}
        <Link
          to="/"
          className="justify-self-center whitespace-nowrap font-headline-lg text-headline-lg tracking-widest text-primary uppercase cursor-pointer"
        >
          AVANA GEMS
        </Link>

        {/* Right: account/cart icons */}
        <div className="flex gap-6 items-center justify-end">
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

      {menuOpen && (
        <nav
          className="md:hidden max-w-7xl w-full mt-4 pt-4 border-t border-outline-variant/30 flex flex-col gap-4"
          aria-label="Mobile"
        >
          {NAV_ITEMS.map((item) => (
            <Link
              key={item.label}
              to={item.to}
              onClick={closeMenu}
              className={
                item.active
                  ? 'font-label-caps text-label-caps text-primary'
                  : NAV_LINK_CLASS
              }
            >
              {item.label}
            </Link>
          ))}

          <Link to="/cart" onClick={closeMenu} className={NAV_LINK_CLASS}>
            Cart{itemCount > 0 ? ` (${itemCount})` : ''}
          </Link>

          {user ? (
            <>
              <Link to="/orders" onClick={closeMenu} className={NAV_LINK_CLASS}>
                Orders
              </Link>
              <button
                type="button"
                className={`${NAV_LINK_CLASS} text-left`}
                onClick={() => {
                  logout()
                  closeMenu()
                }}
              >
                Sign Out
              </button>
            </>
          ) : (
            <Link to="/login" onClick={closeMenu} className={NAV_LINK_CLASS}>
              Sign In
            </Link>
          )}
        </nav>
      )}
    </header>
  )
}
