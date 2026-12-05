import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { listAdminOrders, type AdminOrderSummary, type OrderStatus } from '../../api/admin/orders'
import type { PaymentMode } from '../../api/orders'
import { ApiClientError } from '../../api/client'
import { formatInr } from '../../lib/format'

/**
 * Admin orders list: status/payment-method filters with pagination
 * (Requirement 7.2, 7.3). Links to OrderDetailAdmin for transitions and refunds.
 */

const STATUSES: OrderStatus[] = [
  'COD_CONFIRMED',
  'PENDING_PAYMENT',
  'PAID',
  'PAYMENT_FAILED',
  'EXPIRED',
  'CANCELLED',
  'FULFILLED',
  'SHIPPED',
  'DELIVERED',
  'RTO_RETURNED',
  'COD_SETTLED',
  'REFUNDED',
]

const PAGE_SIZE = 20

const TH_CLASS = 'font-label-caps text-label-caps text-secondary text-left px-3 py-2'
const TD_CLASS = 'px-3 py-2 text-primary border-t border-outline-variant/20'
const SELECT_CLASS =
  'border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300'

function formatDate(iso: string): string {
  return new Date(iso).toLocaleString()
}

export function OrdersAdmin() {
  const [orders, setOrders] = useState<AdminOrderSummary[]>([])
  const [totalPages, setTotalPages] = useState(0)
  const [page, setPage] = useState(0)
  const [status, setStatus] = useState<OrderStatus | ''>('')
  const [paymentMode, setPaymentMode] = useState<PaymentMode | ''>('')
  const [loading, setLoading] = useState(true)
  const [listError, setListError] = useState<string | null>(null)

  const refetch = useCallback(async () => {
    setLoading(true)
    try {
      const res = await listAdminOrders({
        status: status || undefined,
        paymentMode: paymentMode || undefined,
        page,
        size: PAGE_SIZE,
      })
      setOrders(res.content)
      setTotalPages(res.totalPages)
      setListError(null)
    } catch (e) {
      setListError(e instanceof ApiClientError ? e.message : 'Could not load orders.')
    } finally {
      setLoading(false)
    }
  }, [status, paymentMode, page])

  useEffect(() => {
    void refetch()
  }, [refetch])

  return (
    <section aria-label="Orders">
      <h2 className="font-headline-md text-headline-md text-primary mb-6">Orders</h2>

      <div className="flex flex-wrap gap-4 mb-6">
        <label className="flex flex-col gap-1">
          <span className="font-label-caps text-label-caps text-secondary">Status</span>
          <select
            className={SELECT_CLASS}
            value={status}
            onChange={(e) => {
              setPage(0)
              setStatus(e.target.value as OrderStatus | '')
            }}
          >
            <option value="">All statuses</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
        </label>
        <label className="flex flex-col gap-1">
          <span className="font-label-caps text-label-caps text-secondary">Payment mode</span>
          <select
            className={SELECT_CLASS}
            value={paymentMode}
            onChange={(e) => {
              setPage(0)
              setPaymentMode(e.target.value as PaymentMode | '')
            }}
          >
            <option value="">All modes</option>
            <option value="COD">COD</option>
            <option value="ONLINE">ONLINE</option>
          </select>
        </label>
      </div>

      {loading ? (
        <p className="text-secondary">Loading orders…</p>
      ) : listError ? (
        <p role="alert" className="text-error">
          {listError}
        </p>
      ) : orders.length === 0 ? (
        <p className="text-secondary">No orders match.</p>
      ) : (
        <>
          <div className="overflow-x-auto">
            <table className="w-full border border-outline-variant/30">
              <thead>
                <tr>
                  <th className={TH_CLASS}>Order</th>
                  <th className={TH_CLASS}>Status</th>
                  <th className={TH_CLASS}>Payment</th>
                  <th className={TH_CLASS}>Items</th>
                  <th className={TH_CLASS}>Total</th>
                  <th className={TH_CLASS}>Customer</th>
                  <th className={TH_CLASS}>Placed</th>
                  <th className={TH_CLASS}></th>
                </tr>
              </thead>
              <tbody>
                {orders.map((o) => (
                  <tr key={o.id}>
                    <td className={TD_CLASS}>#{o.id}</td>
                    <td className={TD_CLASS}>{o.status}</td>
                    <td className={TD_CLASS}>{o.paymentMode}</td>
                    <td className={TD_CLASS}>{o.itemCount}</td>
                    <td className={TD_CLASS}>{formatInr(o.total)}</td>
                    <td className={TD_CLASS}>{o.customerEmail}</td>
                    <td className={TD_CLASS}>{formatDate(o.createdAt)}</td>
                    <td className={TD_CLASS}>
                      <Link
                        to={`/admin/orders/${o.id}`}
                        className="font-label-caps text-label-caps text-primary hover:opacity-70 transition-opacity duration-300"
                      >
                        View
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {totalPages > 1 && (
            <div className="flex items-center gap-4 mt-6">
              <button
                type="button"
                disabled={page === 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="font-label-caps text-label-caps text-primary hover:opacity-70 transition-opacity duration-300 disabled:opacity-30 disabled:cursor-not-allowed"
              >
                Previous
              </button>
              <span className="font-body-md text-sm text-secondary">
                Page {page + 1} of {totalPages}
              </span>
              <button
                type="button"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="font-label-caps text-label-caps text-primary hover:opacity-70 transition-opacity duration-300 disabled:opacity-30 disabled:cursor-not-allowed"
              >
                Next
              </button>
            </div>
          )}
        </>
      )}
    </section>
  )
}
