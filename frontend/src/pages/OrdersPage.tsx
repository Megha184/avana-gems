import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { listOrders, type OrderSummary } from '../api/orders'
import { formatInr } from '../lib/format'

function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

export function OrdersPage() {
  const [orders, setOrders] = useState<OrderSummary[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    listOrders()
      .then(setOrders)
      .catch(() => setError('Something went wrong loading your orders.'))
  }, [])

  return (
    <section className="orders-page">
      <h1>Your orders</h1>
      {error ? (
        <p className="error">{error}</p>
      ) : orders === null ? (
        <p>Loading orders…</p>
      ) : orders.length === 0 ? (
        <p>No orders yet. Start shopping to place your first order.</p>
      ) : (
        <ul className="orders-list">
          {orders.map((order) => (
            <li key={order.id} className="order-summary-card">
              <Link to={`/orders/${order.id}`}>
                <div className="order-summary-row">
                  <span className="order-summary-id">Order #{order.id}</span>
                  <span className="order-summary-status">{order.status}</span>
                </div>
                <div className="order-summary-row">
                  <span>{formatDate(order.createdAt)}</span>
                  <span>{order.itemCount} item{order.itemCount === 1 ? '' : 's'}</span>
                  <span className="order-summary-total">{formatInr(order.total)}</span>
                </div>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
