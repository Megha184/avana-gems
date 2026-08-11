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
    <section className="orders-page max-w-4xl mx-auto px-margin-mobile md:px-margin-desktop py-16 min-h-[50vh]">
      <h1 className="font-headline-lg text-headline-lg text-on-surface mb-10">Your orders</h1>
      {error ? (
        <p className="error font-body-md text-error">{error}</p>
      ) : orders === null ? (
        <p className="font-body-md text-on-surface-variant">Loading orders…</p>
      ) : orders.length === 0 ? (
        <p className="font-body-md text-on-surface-variant">
          No orders yet. Start shopping to place your first order.
        </p>
      ) : (
        <ul className="orders-list space-y-4">
          {orders.map((order) => (
            <li key={order.id} className="order-summary-card">
              <Link
                to={`/orders/${order.id}`}
                className="block rounded-xl border border-outline-variant/50 bg-pearl-white p-6 hover:border-primary hover:shadow-sm transition-all"
              >
                <div className="order-summary-row flex items-center justify-between mb-3">
                  <span className="order-summary-id font-headline-md text-lg text-on-surface">
                    Order #{order.id}
                  </span>
                  <span className="order-summary-status font-label-caps text-label-caps text-primary bg-primary-fixed/40 px-3 py-1 rounded-full">
                    {order.status}
                  </span>
                </div>
                <div className="order-summary-row flex items-center gap-6 font-body-md text-body-md text-on-surface-variant">
                  <span>{formatDate(order.createdAt)}</span>
                  <span>
                    {order.itemCount} item{order.itemCount === 1 ? '' : 's'}
                  </span>
                  <span className="order-summary-total ml-auto font-semibold text-primary">
                    {formatInr(order.total)}
                  </span>
                </div>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
