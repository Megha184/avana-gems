import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'
import { formatInr } from '../lib/format'

// Neutral on-brand placeholder shown if a product thumbnail fails to load.
const PLACEHOLDER_IMAGE =
  "data:image/svg+xml;utf8," +
  encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" width="80" height="96" viewBox="0 0 80 96">' +
      '<rect width="80" height="96" fill="#efe9df"/>' +
      '<path d="M40 34l14 20H26z" fill="none" stroke="#b7ab97" stroke-width="2"/>' +
      '</svg>',
  )

export function CartPage() {
  const { user } = useAuth()
  const { cart, update, remove } = useCart()
  const navigate = useNavigate()

  if (!cart || cart.items.length === 0) {
    return (
      <section className="cart-page max-w-3xl mx-auto px-margin-mobile md:px-margin-desktop py-16 min-h-[50vh]">
        <h1 className="font-headline-lg text-headline-lg text-on-surface mb-4">Your Cart</h1>
        <p className="font-body-md text-body-md text-on-surface-variant">
          Your cart is empty.{' '}
          <Link to="/shop" className="text-primary underline underline-offset-4 hover:opacity-70">
            Continue shopping
          </Link>
        </p>
      </section>
    )
  }

  return (
    <section className="cart-page max-w-5xl mx-auto px-margin-mobile md:px-margin-desktop py-16">
      <h1 className="font-headline-lg text-headline-lg text-on-surface mb-10">Your Cart</h1>
      <ul className="cart-items divide-y divide-outline-variant/40 border-y border-outline-variant/40">
        {cart.items.map((item) => (
          <li
            key={item.variantId}
            className="cart-item flex flex-col sm:flex-row sm:items-center gap-4 py-6"
          >
            <Link
              to={`/products/${item.productSlug}`}
              className="shrink-0"
              aria-label={`View ${item.productName}`}
            >
              <img
                src={`/products/${item.productSlug}.jpg`}
                alt={item.productName}
                className="w-20 h-24 object-cover rounded-lg bg-surface-container-low"
                loading="lazy"
                onError={(e) => {
                  // Degrade gracefully when the product image is missing:
                  // swap in a neutral on-brand placeholder instead of a broken icon.
                  const img = e.currentTarget
                  if (img.dataset.fallback === 'true') return
                  img.dataset.fallback = 'true'
                  img.src = PLACEHOLDER_IMAGE
                }}
              />
            </Link>
            <div className="cart-item-info flex-1 min-w-0">
              <Link
                to={`/products/${item.productSlug}`}
                className="cart-item-name block font-headline-md text-lg text-on-surface hover:text-primary transition-colors"
              >
                {item.productName}
              </Link>
              <p className="cart-item-variant font-label-caps text-label-caps text-on-surface-variant mt-1">
                {item.variantLabel}
              </p>
              <p className="cart-item-price font-body-md text-body-md text-primary font-semibold mt-1">
                {formatInr(item.unitSellingPrice)}
              </p>
            </div>
            <div className="flex items-center justify-between gap-4 sm:contents">
              <div className="cart-item-qty flex items-center border border-outline-variant rounded-full">
                <button
                  type="button"
                  onClick={() => update(item.variantId, item.qty - 1)}
                  disabled={item.qty <= 1}
                  aria-label={`Decrease quantity of ${item.productName}`}
                  className="w-9 h-9 flex items-center justify-center text-primary text-lg disabled:opacity-30 hover:bg-primary-fixed/40 rounded-full"
                >
                  −
                </button>
                <span className="w-8 text-center font-body-md">{item.qty}</span>
                <button
                  type="button"
                  onClick={() => update(item.variantId, item.qty + 1)}
                  disabled={item.qty >= item.stockQty}
                  aria-label={`Increase quantity of ${item.productName}`}
                  className="w-9 h-9 flex items-center justify-center text-primary text-lg disabled:opacity-30 hover:bg-primary-fixed/40 rounded-full"
                >
                  +
                </button>
              </div>
              <p className="cart-item-line-total sm:w-28 sm:text-right font-headline-md text-lg text-on-surface">
                {formatInr(item.lineTotal)}
              </p>
              <button
                type="button"
                className="cart-item-remove font-label-caps text-label-caps text-on-surface-variant hover:text-error underline underline-offset-4"
                onClick={() => remove(item.variantId)}
              >
                Remove
              </button>
            </div>
          </li>
        ))}
      </ul>
      <div className="cart-summary flex flex-col sm:flex-row sm:items-center sm:justify-between gap-6 pt-8">
        <p className="cart-subtotal font-body-lg text-body-lg text-on-surface">
          Subtotal: <strong className="text-primary">{formatInr(cart.subtotal)}</strong>
        </p>
        <button
          type="button"
          className="rounded-full bg-primary px-10 py-4 font-label-caps text-label-caps text-on-primary shadow-sm transition-transform active:scale-[0.98] hover:opacity-95"
          onClick={() => navigate(user ? '/checkout' : '/login?redirect=/checkout')}
        >
          {user ? 'Proceed to checkout' : 'Sign in to checkout'}
        </button>
      </div>
    </section>
  )
}
