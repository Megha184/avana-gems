import { Link, NavLink, Outlet } from 'react-router-dom'

const ADMIN_NAV = [
  { to: '/admin/products', label: 'Products' },
  { to: '/admin/inventory', label: 'Inventory' },
  { to: '/admin/orders', label: 'Orders' },
  { to: '/admin/coupons', label: 'Coupons' },
  { to: '/admin/blog', label: 'Blog' },
  { to: '/admin/quiz', label: 'Quiz' },
  { to: '/admin/reviews', label: 'Reviews' },
  { to: '/admin/content', label: 'Content' },
  { to: '/admin/reports', label: 'Reports' },
]

const NAV_LINK_CLASS =
  'font-label-caps text-label-caps transition-colors duration-300 pb-1 border-b'

export function AdminLayout() {
  return (
    <div className="max-w-7xl mx-auto w-full px-margin-mobile md:px-margin-desktop py-8">
      <div className="flex flex-wrap items-baseline justify-between gap-4 mb-6">
        <h1 className="font-headline-lg text-headline-lg tracking-widest text-primary uppercase">
          Admin
        </h1>
        <Link
          to="/"
          className="font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300"
        >
          ← Back to Storefront
        </Link>
      </div>
      <nav className="flex flex-wrap gap-6 border-b border-outline-variant/30 pb-4 mb-8" aria-label="Admin">
        {ADMIN_NAV.map(({ to, label }) => (
          <NavLink
            key={to}
            to={to}
            className={({ isActive }) =>
              `${NAV_LINK_CLASS} ${
                isActive
                  ? 'text-primary border-primary'
                  : 'text-secondary border-transparent hover:text-primary'
              }`
            }
          >
            {label}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </div>
  )
}
