import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  getAdminOrder,
  refundOrder,
  transitionOrder,
  type AdminOrderDetail,
  type OrderStatus,
} from '../../api/admin/orders'
import { ApiClientError } from '../../api/client'
import { formatInr } from '../../lib/format'

/**
 * Admin order detail: shows only the legal next transitions for the current
 * status (none for terminal statuses); FULFILLED -> SHIPPED requires a
 * tracking reference and courier before submitting; refund action asks for
 * confirmation before calling the API (Requirement 7.3, 7.6). The
 * needs-manual-review indicator (oversell at confirmation, coupon exhaustion
 * at PAID) is surfaced when present.
 */

const TD_LABEL = 'font-label-caps text-label-caps text-secondary'
const TD_VALUE = 'text-primary'

function formatDate(iso: string): string {
  return new Date(iso).toLocaleString()
}

function buildWhatsAppInvoiceUrl(order: AdminOrderDetail): string {
  const digits = order.shipTo.phone.replace(/\D/g, '').replace(/^0+/, '')
  const phone = digits.length === 10 ? `91${digits}` : digits
  const itemsText = order.items
    .map((item) => `• ${item.productName} (${item.variantLabel}) × ${item.qty} — ${formatInr(item.lineTotal)}`)
    .join('\n')
  const addressLines = [
    order.shipTo.name,
    order.shipTo.line1,
    order.shipTo.line2,
    `${order.shipTo.city}, ${order.shipTo.state} - ${order.shipTo.pincode}`,
  ]
    .filter(Boolean)
    .join('\n')

  const message = [
    `*Avana Gems — Order & Invoice Summary*`,
    ``,
    `*Order ID:* #${order.id}`,
    `*Status:* ${order.status}`,
    `*Payment:* ${order.paymentMode}`,
    ``,
    `*Items:*`,
    itemsText,
    ``,
    `*Total:* ${formatInr(order.total)}`,
    ``,
    `*Delivery Address:*`,
    addressLines,
    ``,
    `*View Order & Download GST Invoice:*`,
    `https://avanagems.com/orders/${order.id}`,
    ``,
    `Thank you for choosing Avana Gems!`,
  ].join('\n')

  return `https://wa.me/${phone}?text=${encodeURIComponent(message)}`
}

export function OrderDetailAdmin() {
  const { id } = useParams<{ id: string }>()
  const [order, setOrder] = useState<AdminOrderDetail | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [trackingRef, setTrackingRef] = useState('')
  const [courier, setCourier] = useState('')
  const [transitioning, setTransitioning] = useState<OrderStatus | null>(null)
  const [refunding, setRefunding] = useState(false)

  const refetch = useCallback(async () => {
    const orderId = Number(id)
    if (!id || Number.isNaN(orderId)) {
      setLoadError('Order not found.')
      return
    }
    try {
      setOrder(await getAdminOrder(orderId))
      setLoadError(null)
    } catch (e) {
      setLoadError(
        e instanceof ApiClientError && e.status === 404 ? 'Order not found.' : 'Could not load this order.',
      )
    }
  }, [id])

  useEffect(() => {
    void refetch()
  }, [refetch])

  const handleTransition = async (target: OrderStatus) => {
    if (!order) return
    setActionError(null)
    setNotice(null)
    if (order.status === 'FULFILLED' && target === 'SHIPPED') {
      if (!trackingRef.trim() || !courier.trim()) {
        setActionError('Tracking reference and courier are required to mark this order shipped.')
        return
      }
    }
    setTransitioning(target)
    try {
      await transitionOrder(order.id, {
        target,
        ...(order.status === 'FULFILLED' && target === 'SHIPPED'
          ? { trackingRef: trackingRef.trim(), courier: courier.trim() }
          : {}),
      })
      setTrackingRef('')
      setCourier('')
      setNotice(`Order #${order.id} moved to ${target}.`)
      await refetch()
    } catch (e) {
      setActionError(e instanceof ApiClientError ? e.message : 'Could not apply that transition.')
    } finally {
      setTransitioning(null)
    }
  }

  const handleRefund = async () => {
    if (!order) return
    if (!window.confirm(`Refund order #${order.id}? This cannot be undone.`)) return
    setActionError(null)
    setNotice(null)
    setRefunding(true)
    try {
      await refundOrder(order.id)
      setNotice(`Order #${order.id} refund initiated.`)
      await refetch()
    } catch (e) {
      setActionError(e instanceof ApiClientError ? e.message : 'Could not initiate the refund.')
    } finally {
      setRefunding(false)
    }
  }

  if (loadError) {
    return (
      <section aria-label="Order detail">
        <p role="alert" className="text-error">
          {loadError}
        </p>
        <Link to="/admin/orders" className="font-label-caps text-label-caps text-primary underline underline-offset-4">
          Back to orders
        </Link>
      </section>
    )
  }

  if (!order) {
    return (
      <section aria-label="Order detail">
        <p className="text-secondary">Loading order…</p>
      </section>
    )
  }

  return (
    <section aria-label="Order detail">
      <Link
        to="/admin/orders"
        className="font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300 mb-4 inline-block"
      >
        ← Back to orders
      </Link>

      <div className="flex items-center justify-between mb-6 flex-wrap gap-2">
        <h2 className="font-headline-md text-headline-md text-primary">Order #{order.id}</h2>
        <div className="flex items-center gap-3 flex-wrap">
          <a
            href={buildWhatsAppInvoiceUrl(order)}
            target="_blank"
            rel="noopener noreferrer"
            className="font-label-caps text-label-caps px-4 py-1.5 border border-primary text-primary hover:bg-primary hover:text-on-primary transition-colors duration-300 rounded-full"
          >
            Send Invoice on WhatsApp
          </a>
          <span className="font-label-caps text-label-caps text-primary border border-primary-container px-3 py-1 rounded-full">
            {order.status}
          </span>
        </div>
      </div>

      {order.needsManualReview && (
        <p role="alert" className="mb-6 rounded-lg bg-error-container px-4 py-3 text-sm text-on-error-container">
          Needs manual review{order.needsManualReviewReason ? `: ${order.needsManualReviewReason}` : '.'}
        </p>
      )}

      {notice && (
        <p className="mb-4 rounded-lg bg-emerald-accent/15 border border-emerald-accent/40 px-4 py-3 font-body-md text-sm text-on-surface">
          {notice}
        </p>
      )}
      {actionError && (
        <p role="alert" className="mb-4 rounded-lg bg-error-container px-4 py-3 text-sm text-on-error-container">
          {actionError}
        </p>
      )}

      <div className="grid md:grid-cols-2 gap-8 mb-8">
        <div className="flex flex-col gap-2">
          <h3 className="font-label-caps text-label-caps text-primary mb-2">Ship to</h3>
          <p className={TD_VALUE}>{order.shipTo.name}</p>
          <p className={TD_VALUE}>{order.shipTo.line1}</p>
          {order.shipTo.line2 && <p className={TD_VALUE}>{order.shipTo.line2}</p>}
          <p className={TD_VALUE}>
            {order.shipTo.city}, {order.shipTo.state} {order.shipTo.pincode}
          </p>
          <p className={TD_VALUE}>{order.shipTo.phone}</p>
        </div>
        <div className="flex flex-col gap-2">
          <h3 className="font-label-caps text-label-caps text-primary mb-2">Order info</h3>
          <p><span className={TD_LABEL}>Customer: </span><span className={TD_VALUE}>{order.customerEmail}</span></p>
          <p><span className={TD_LABEL}>Payment: </span><span className={TD_VALUE}>{order.paymentMode}</span></p>
          <p><span className={TD_LABEL}>Placed: </span><span className={TD_VALUE}>{formatDate(order.createdAt)}</span></p>
          {order.trackingRef && (
            <p><span className={TD_LABEL}>Tracking: </span><span className={TD_VALUE}>{order.trackingRef} ({order.courier})</span></p>
          )}
        </div>
      </div>

      <h3 className="font-label-caps text-label-caps text-primary mb-3">Items</h3>
      <div className="overflow-x-auto mb-8">
        <table className="w-full border border-outline-variant/30">
          <thead>
            <tr>
              <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">Product</th>
              <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">SKU</th>
              <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">Qty</th>
              <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">Line total</th>
            </tr>
          </thead>
          <tbody>
            {order.items.map((item) => (
              <tr key={item.sku}>
                <td className="px-3 py-2 text-primary border-t border-outline-variant/20">
                  {item.productName} — {item.variantLabel}
                </td>
                <td className="px-3 py-2 text-primary border-t border-outline-variant/20">{item.sku}</td>
                <td className="px-3 py-2 text-primary border-t border-outline-variant/20">{item.qty}</td>
                <td className="px-3 py-2 text-primary border-t border-outline-variant/20">{formatInr(item.lineTotal)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="max-w-sm ml-auto mb-10 flex flex-col gap-1">
        <p className="flex justify-between"><span className={TD_LABEL}>Subtotal</span><span className={TD_VALUE}>{formatInr(order.subtotal)}</span></p>
        {order.couponDiscount > 0 && (
          <p className="flex justify-between"><span className={TD_LABEL}>Coupon discount</span><span className={TD_VALUE}>-{formatInr(order.couponDiscount)}</span></p>
        )}
        <p className="flex justify-between"><span className={TD_LABEL}>GST</span><span className={TD_VALUE}>{formatInr(order.gstAmount)}</span></p>
        {order.codFee > 0 && (
          <p className="flex justify-between"><span className={TD_LABEL}>COD fee</span><span className={TD_VALUE}>{formatInr(order.codFee)}</span></p>
        )}
        {order.prepaidDiscount > 0 && (
          <p className="flex justify-between"><span className={TD_LABEL}>Prepaid discount</span><span className={TD_VALUE}>-{formatInr(order.prepaidDiscount)}</span></p>
        )}
        <p className="flex justify-between font-headline-md text-base pt-2 border-t border-outline-variant/30">
          <span>Total</span><span>{formatInr(order.total)}</span>
        </p>
      </div>

      <h3 className="font-label-caps text-label-caps text-primary mb-3">Actions</h3>
      {order.nextTransitions.length === 0 ? (
        <p className="text-secondary mb-6">No further transitions — this order is in a terminal status.</p>
      ) : (
        <div className="flex flex-col gap-4 mb-6">
          {order.status === 'FULFILLED' && order.nextTransitions.includes('SHIPPED') && (
            <div className="flex flex-wrap gap-3 items-end">
              <label className="flex flex-col gap-1">
                <span className={TD_LABEL}>Tracking reference</span>
                <input
                  type="text"
                  value={trackingRef}
                  onChange={(e) => setTrackingRef(e.target.value)}
                  className="border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300"
                />
              </label>
              <label className="flex flex-col gap-1">
                <span className={TD_LABEL}>Courier</span>
                <input
                  type="text"
                  value={courier}
                  onChange={(e) => setCourier(e.target.value)}
                  className="border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300"
                />
              </label>
            </div>
          )}
          <div className="flex flex-wrap gap-3">
            {order.nextTransitions.map((target) => (
              <button
                key={target}
                type="button"
                disabled={transitioning !== null}
                onClick={() => void handleTransition(target)}
                className="rounded-full bg-primary px-5 py-2 font-label-caps text-label-caps text-on-primary hover:opacity-95 active:scale-[0.98] disabled:opacity-50"
              >
                {transitioning === target ? 'Applying…' : `Move to ${target}`}
              </button>
            ))}
          </div>
        </div>
      )}

      <button
        type="button"
        disabled={refunding}
        onClick={() => void handleRefund()}
        className="rounded-full border border-error text-error px-5 py-2 font-label-caps text-label-caps hover:bg-error-container disabled:opacity-50"
      >
        {refunding ? 'Refunding…' : 'Refund order'}
      </button>
    </section>
  )
}
