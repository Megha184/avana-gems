import { Link, useNavigate } from 'react-router-dom'
import { useCart } from '../cart/CartContext'
import { formatInr } from '../lib/format'

export function CartPage() {
  const { cart, update, remove } = useCart()
  const navigate = useNavigate()

  if (!cart || cart.items.length === 0) {
    return (
      <section className="cart-page">
        <h1>Your Cart</h1>
        <p>
          Your cart is empty. <Link to="/shop">Continue shopping</Link>
        </p>
      </section>
    )
  }

  return (
    <section className="cart-page">
      <h1>Your Cart</h1>
      <ul className="cart-items">
        {cart.items.map((item) => (
          <li key={item.variantId} className="cart-item">
            <div className="cart-item-info">
              <p className="cart-item-name">{item.productName}</p>
              <p className="cart-item-variant">{item.variantLabel}</p>
              <p className="cart-item-price">{formatInr(item.unitSellingPrice)}</p>
            </div>
            <div className="cart-item-qty">
              <button
                type="button"
                onClick={() => update(item.variantId, item.qty - 1)}
                disabled={item.qty <= 1}
                aria-label={`Decrease quantity of ${item.productName}`}
              >
                −
              </button>
              <span>{item.qty}</span>
              <button
                type="button"
                onClick={() => update(item.variantId, item.qty + 1)}
                disabled={item.qty >= item.stockQty}
                aria-label={`Increase quantity of ${item.productName}`}
              >
                +
              </button>
            </div>
            <p className="cart-item-line-total">{formatInr(item.lineTotal)}</p>
            <button
              type="button"
              className="cart-item-remove"
              onClick={() => remove(item.variantId)}
            >
              Remove
            </button>
          </li>
        ))}
      </ul>
      <div className="cart-summary">
        <p className="cart-subtotal">
          Subtotal: <strong>{formatInr(cart.subtotal)}</strong>
        </p>
        <button type="button" className="buy-now" onClick={() => navigate('/checkout')}>
          Proceed to checkout
        </button>
      </div>
    </section>
  )
}
