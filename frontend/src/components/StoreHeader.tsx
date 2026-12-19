import { useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { getPublishedContent } from '../api/content'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'

const NAV_LINK_CLASS =
  'whitespace-nowrap font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300'
const ICON_BUTTON_CLASS = 'text-primary hover:opacity-70 transition-opacity duration-300 active:scale-95'

const NAV_ITEMS = [
  { label: 'Collections', to: '/shop' },
  { label: 'Quiz', to: '/quiz' },
  { label: 'Journal', to: '/journal' },
  { label: 'Our Philosophy', to: '/philosophy' },
]

export function StoreHeader() {
  const { user, logout } = useAuth()
  const { itemCount } = useCart()
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const [menuOpen, setMenuOpen] = useState(false)
  const [searchOpen, setSearchOpen] = useState(false)
  const [searchQuery, setSearchQuery] = useState('')
  const [announcementHtml, setAnnouncementHtml] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    getPublishedContent()
      .then((published) => {
        if (cancelled) return
        const banner = (published.RICH_TEXT ?? []).find((b) => b.blockKey === 'site.announcement')
        const html = (banner?.payload as { html?: string } | undefined)?.html?.trim()
        if (html) setAnnouncementHtml(html)
      })
      .catch(() => {
        // Optional promo banner: omit silently on error or in unit tests.
      })
    return () => {
      cancelled = true
    }
  }, [])

  const closeMenu = () => setMenuOpen(false)

  const submitSearch = (e: FormEvent) => {
    e.preventDefault()
    const q = searchQuery.trim()
    if (!q) return
    navigate(`/shop?q=${encodeURIComponent(q)}`)
    setSearchOpen(false)
    setSearchQuery('')
  }

  return (
    <header className="fixed top-0 left-0 w-full z-50 bg-pearl-white/80 backdrop-blur-md glass-effect border-b border-outline-variant/30 shadow-sm flex flex-col items-center">
      {announcementHtml && (
        <div
          className="w-full bg-on-background text-white text-center text-xs tracking-wider py-1.5 px-4 [&_a]:underline"
          dangerouslySetInnerHTML={{ __html: announcementHtml }}
        />
      )}
      <div className="max-w-7xl w-full grid grid-cols-[1fr_auto_1fr] items-center gap-2 sm:gap-4 py-3 sm:py-4 px-margin-mobile md:px-margin-desktop">
        {/* Left: mobile menu button + desktop nav */}
        <div className="flex items-center justify-start">
          <button
            type="button"
            className="lg:hidden text-primary p-2 -ml-2 inline-flex items-center justify-center touch-manipulation"
            aria-label={menuOpen ? 'Close menu' : 'Open menu'}
            aria-expanded={menuOpen}
            onClick={() => {
              setMenuOpen((open) => !open)
              setSearchOpen(false)
            }}
          >
            <span className="material-symbols-outlined" aria-hidden="true">{menuOpen ? 'close' : 'menu'}</span>
          </button>

          <nav className="hidden lg:flex items-center gap-6" aria-label="Main">
            <Link to="/" className={ICON_BUTTON_CLASS} aria-label="Home">
              <span className="material-symbols-outlined" aria-hidden="true">home</span>
            </Link>

            {NAV_ITEMS.map((item) => (
              <Link
                key={item.label}
                to={item.to}
                className={
                  pathname === item.to
                    ? 'whitespace-nowrap font-label-caps text-label-caps text-primary border-b border-primary pb-1'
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
          className="justify-self-center whitespace-nowrap font-headline-lg text-lg sm:text-headline-lg tracking-[0.12em] sm:tracking-widest text-primary uppercase cursor-pointer"
        >
          AVANA GEMS
        </Link>

        {/* Right: account/cart icons */}
        <div className="flex gap-1.5 sm:gap-5 lg:gap-6 items-center justify-end">
          {searchOpen && (
            <form onSubmit={submitSearch} className="hidden lg:flex items-center gap-1.5">
              <input
                type="search"
                autoFocus
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                onBlur={() => {
                  if (!searchQuery.trim()) setSearchOpen(false)
                }}
                placeholder="Search products…"
                aria-label="Search products"
                className="w-44 border-b border-primary bg-transparent px-1 py-1 text-sm text-primary focus:outline-none"
              />
              <button type="submit" className={`${ICON_BUTTON_CLASS} p-1.5 touch-manipulation`} aria-label="Submit search">
                <span className="material-symbols-outlined" aria-hidden="true">search</span>
              </button>
            </form>
          )}
          <button
            type="button"
            className={`${ICON_BUTTON_CLASS} p-1.5 touch-manipulation ${searchOpen ? 'lg:hidden' : ''}`}
            aria-label={searchOpen ? 'Close search' : 'Search'}
            aria-expanded={searchOpen}
            onClick={() => {
              setSearchOpen((open) => !open)
              setMenuOpen(false)
            }}
          >
            <span className="material-symbols-outlined" aria-hidden="true">{searchOpen ? 'close' : 'search'}</span>
          </button>

          <Link to="/cart" className={`${ICON_BUTTON_CLASS} p-1.5 touch-manipulation relative`} aria-label="Cart">
            <span className="material-symbols-outlined" aria-hidden="true">shopping_bag</span>
            {itemCount > 0 && (
              <span className="absolute -top-1 -right-1 min-w-[16px] h-4 px-1 flex items-center justify-center bg-primary text-on-primary text-[10px] rounded-full">
                {itemCount}
              </span>
            )}
          </Link>

          {user ? (
            <>
              <Link to="/orders" className={`hidden lg:inline-block ${NAV_LINK_CLASS}`}>
                Orders
              </Link>
              <button type="button" className={`hidden lg:inline-block ${NAV_LINK_CLASS}`} onClick={logout}>
                Sign Out
              </button>
            </>
          ) : (
            <Link to="/login" className={`hidden lg:inline-block ${NAV_LINK_CLASS}`}>
              Sign In
            </Link>
          )}
        </div>
      </div>

      {searchOpen && (
        <form
          onSubmit={submitSearch}
          className="lg:hidden max-w-7xl w-full px-margin-mobile md:px-margin-desktop pb-3 pt-2 border-t border-outline-variant/20 flex items-center gap-2"
        >
          <input
            type="search"
            autoFocus
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search gemstones, bracelets…"
            aria-label="Search products"
            className="flex-1 min-w-0 border-b border-primary bg-transparent px-1 py-2 text-sm text-primary focus:outline-none"
          />
          <button
            type="submit"
            className={`${ICON_BUTTON_CLASS} px-3 py-1.5 font-label-caps text-label-caps border border-primary rounded-full touch-manipulation`}
            aria-label="Submit search"
          >
            Search
          </button>
        </form>
      )}

      {menuOpen && (
        <nav
          className="lg:hidden max-w-7xl w-full px-margin-mobile md:px-margin-desktop pb-4 pt-4 border-t border-outline-variant/30 flex flex-col gap-4"
          aria-label="Mobile"
        >
          <Link to="/" onClick={closeMenu} className={pathname === '/' ? 'font-label-caps text-label-caps text-primary' : NAV_LINK_CLASS}>
            Home
          </Link>

          {NAV_ITEMS.map((item) => (
            <Link
              key={item.label}
              to={item.to}
              onClick={closeMenu}
              className={
                pathname === item.to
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
