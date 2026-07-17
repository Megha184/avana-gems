import { useEffect, useState } from 'react'
import { useParams, useSearchParams } from 'react-router-dom'
import { ApiClientError } from '../api/client'
import { getOrder, type Order } from '../api/orders'
import { formatInr } from '../lib/format'

export function OrderDetailPage() {
  const { id } = useParams<{ id: string }>()
  const [searchParams] = useSearchParams()
  const justPlaced = searchParams.get('placed') === '1'
  const [order, setOrder] = useState<Order | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    setOrder(null)
    setError(null)
    const orderId = Number(id)
    if (!id || Number.isNaN(orderId)) {
      setError('Order not found.')
      return
    }
    getOrder(orderId)
      .then(setOrder)
      .catch((e) => {
        if (e instanceof ApiClientError && e.status === 404) {
          setError('Order not found.')
        } else {
          setError('Something went wrong loading this order.')
        }
      })
  }, [id])

  if (error) {
    return (
      <section className="order-detail-page">
        <p className="error">{error}</p>
      </section>
    )
  }

  if (!order) {
    return (
      <section className="order-detail-page">
        <p>Loading order…</p>
      </section>
    )
  }

  const { shipTo } = order

  return (
    <section className="order-detail-page">
      {justPlaced && (
        <p className="order-placed-banner">Thank you — your COD order is confirmed.</p>
      )}
      <h1>Order #{order.id}</h1>
      <p className="order-status">Status: {order.status}</p>

      <div className="checkout-section">
        <h2>Ship to</h2>
        <p>
          {shipTo.name}, {shipTo.line1}
          {shipTo.line2 ? `, ${shipTo.line2}` : ''}, {shipTo.city}, {shipTo.state} - {shipTo.pincode}
          {' '}({shipTo.phone})
        </p>
      </div>

      <div className="checkout-section">
        <h2>Items</h2>
        <ul className="order-items-list">
          {order.items.map((item) => (
            <li key={item.sku} className="order-item-row">
              <div>
                <p className="cart-item-name">{item.productName}</p>
                <p className="cart-item-variant">{item.variantLabel}</p>
              </div>
              <span>Qty {item.qty}</span>
              <span>{formatInr(item.unitSellingPrice)}</span>
              <span className="cart-item-line-total">{formatInr(item.lineTotal)}</span>
            </li>
          ))}
        </ul>
      </div>

      <div className="checkout-section">
        <h2>Price breakdown</h2>
        <dl className="price-summary">
          <div className="price-row">
            <dt>Subtotal</dt>
            <dd>{formatInr(order.subtotal)}</dd>
          </div>
          <div className="price-row">
            <dt>GST (incl.)</dt>
            <dd>{formatInr(order.gstAmount)}</dd>
          </div>
          <div className="price-row">
            <dt>COD fee</dt>
            <dd>{formatInr(order.codFee)}</dd>
          </div>
          <div className="price-row price-row-total">
            <dt>Total</dt>
            <dd>{formatInr(order.total)}</dd>
          </div>
        </dl>
      </div>
    </section>
  )
}
