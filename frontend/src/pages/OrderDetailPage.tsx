import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { ApiClientError } from '../api/client'
import { downloadGuestInvoice, downloadInvoice, getGuestOrder, getOrder, type Order } from '../api/orders'
import { getGuestOrderPaymentInit, getOrderPaymentInit, verifyGuestPayment, verifyPayment } from '../api/payments'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'
import { formatInr } from '../lib/format'
import { CheckoutError, openCheckout } from '../lib/razorpay'

// Mirrors InvoiceController's CONFIRMED_STATUSES — the set of order statuses
// the backend will actually render an invoice for.
const INVOICEABLE_STATUSES = new Set([
  'PAID',
  'COD_CONFIRMED',
  'FULFILLED',
  'SHIPPED',
  'DELIVERED',
  'COD_SETTLED',
  'REFUNDED',
])

const COD_PLACED_MESSAGE = 'Thank you — your COD order is confirmed.'
const ONLINE_PENDING_PAYMENT_MESSAGE =
  "Thank you — your order has been placed. We'll confirm your payment shortly."
const ONLINE_PAID_MESSAGE = 'Thank you — your payment is confirmed and your ritual is sealed.'

const STATUS_LABELS: Record<string, string> = {
  PENDING_PAYMENT: 'Awaiting payment',
  PAYMENT_FAILED: 'Payment failed',
  PAID: 'Paid',
  COD_CONFIRMED: 'Confirmed (Cash on Delivery)',
  FULFILLED: 'Packed',
  SHIPPED: 'Shipped',
  DELIVERED: 'Delivered',
  COD_SETTLED: 'Delivered & Paid',
  CANCELLED: 'Cancelled',
  REFUNDED: 'Refunded',
  EXPIRED: 'Expired',
}

function formatStatus(status: string): string {
  return STATUS_LABELS[status] ?? status
}

function getOrderPlacedMessage(order: Order): string {
  if (order.paymentMode === 'COD') return COD_PLACED_MESSAGE
  return order.status === 'PENDING_PAYMENT' ? ONLINE_PENDING_PAYMENT_MESSAGE : ONLINE_PAID_MESSAGE
}

export function OrderDetailPage({ guest = false }: { guest?: boolean }) {
  const { id } = useParams<{ id: string }>()
  const [searchParams] = useSearchParams()
  const { user } = useAuth()
  const { refresh: refreshCart, clearGuestCart } = useCart()
  const justPlaced = searchParams.get('placed') === '1'
  const guestToken = guest ? (searchParams.get('token') ?? '') : ''
  const [order, setOrder] = useState<Order | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [invoiceError, setInvoiceError] = useState<string | null>(null)
  const [downloadingInvoice, setDownloadingInvoice] = useState(false)
  const [retryingPayment, setRetryingPayment] = useState(false)
  const [paymentError, setPaymentError] = useState<string | null>(null)
  const [paymentNotice, setPaymentNotice] = useState<string | null>(null)

  useEffect(() => {
    setOrder(null)
    setError(null)
    const orderId = Number(id)
    if (!id || Number.isNaN(orderId) || (guest && !guestToken)) {
      setError('Order not found.')
      return
    }
    const load = guest ? getGuestOrder(orderId, guestToken) : getOrder(orderId)
    load
      .then(setOrder)
      .catch((e) => {
        if (e instanceof ApiClientError && e.status === 404) {
          setError('Order not found.')
        } else {
          setError('Something went wrong loading this order.')
        }
      })
  }, [id, guest, guestToken])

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

  const handleDownloadInvoice = async () => {
    setInvoiceError(null)
    setDownloadingInvoice(true)
    try {
      const blob = guest
        ? await downloadGuestInvoice(order.id, guestToken)
        : await downloadInvoice(order.id)
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = `avna-invoice-${order.id}.pdf`
      link.click()
      URL.revokeObjectURL(url)
    } catch (e) {
      if (e instanceof ApiClientError) setInvoiceError(e.message)
      else setInvoiceError('Could not download the invoice. Please try again.')
    } finally {
      setDownloadingInvoice(false)
    }
  }

  const handleRetryPayment = async () => {
    setPaymentError(null)
    setPaymentNotice(null)
    setRetryingPayment(true)
    try {
      const init = guest
        ? await getGuestOrderPaymentInit(order.id, guestToken)
        : await getOrderPaymentInit(order.id)
      const success = await openCheckout({
        keyId: init.keyId,
        razorpayOrderId: init.razorpayOrderId,
        amountPaise: init.amountPaise,
        currency: init.currency,
        name: 'Avana Gems',
        prefill: {
          name: order.shipTo.name || user?.name,
          email: user?.email,
          contact: order.shipTo.phone,
        },
      })
      if (guest) {
        await verifyGuestPayment({
          orderId: order.id,
          guestToken,
          razorpayOrderId: success.razorpayOrderId,
          razorpayPaymentId: success.razorpayPaymentId,
          razorpaySignature: success.razorpaySignature,
        })
        setPaymentNotice('Payment submitted — we are confirming your order now.')
        const updated = await getGuestOrder(order.id, guestToken)
        setOrder(updated)
        clearGuestCart?.()
      } else {
        await verifyPayment({
          razorpayOrderId: success.razorpayOrderId,
          razorpayPaymentId: success.razorpayPaymentId,
          razorpaySignature: success.razorpaySignature,
        })
        setPaymentNotice('Payment submitted — we are confirming your order now.')
        const updated = await getOrder(order.id)
        setOrder(updated)
        await refreshCart()
      }
    } catch (e) {
      if (e instanceof CheckoutError) {
        setPaymentError(e.message)
      } else if (e instanceof ApiClientError) {
        setPaymentError(e.message)
      } else {
        setPaymentError("We couldn't confirm your payment yet. Please check back in a moment.")
      }
    } finally {
      setRetryingPayment(false)
    }
  }

  return (
    <section className="order-detail-page max-w-2xl mx-auto px-margin-mobile md:px-margin-desktop py-16 [&_.checkout-section]:border-b [&_.checkout-section]:border-outline-variant/40 [&_.checkout-section]:py-6 [&_h2]:font-headline-md [&_h2]:text-headline-md [&_h2]:text-on-surface [&_h2]:mb-4 [&_.price-row]:flex [&_.price-row]:justify-between [&_.price-row]:py-1 [&_.price-row-total]:border-t [&_.price-row-total]:border-outline-variant/40 [&_.price-row-total]:mt-2 [&_.price-row-total]:pt-2 [&_.price-row-total]:font-bold [&_.order-items-list]:list-none [&_.order-items-list]:p-0 [&_.order-item-row]:flex [&_.order-item-row]:justify-between [&_.order-item-row]:items-center [&_.order-item-row]:gap-4 [&_.order-item-row]:py-2">
      {justPlaced && (
        <p className="order-placed-banner rounded-xl border border-emerald-accent/40 bg-emerald-accent/10 px-5 py-4 font-body-md text-on-surface mb-6">
          {getOrderPlacedMessage(order)}
          {guest && (
            <span className="block text-sm text-on-surface-variant mt-1">
              Bookmark this link to check your order status or download your invoice later.
            </span>
          )}
        </p>
      )}
      <h1 className="font-headline-lg text-headline-lg text-on-surface">Order #{order.id}</h1>
      <p className="order-status font-label-caps text-label-caps text-primary bg-primary-fixed/40 inline-block px-3 py-1 rounded-full mt-3 mb-2">
        Status: {formatStatus(order.status)}
      </p>

      {order.status === 'PENDING_PAYMENT' && (
        <div className="mt-3 mb-2 space-y-2">
          <button
            type="button"
            onClick={handleRetryPayment}
            disabled={retryingPayment}
            className="inline-block rounded-full bg-primary text-on-primary py-2.5 px-6 font-label-caps text-label-caps tracking-widest hover:opacity-95 transition-opacity disabled:opacity-50"
          >
            {retryingPayment ? 'Processing payment…' : 'Retry payment'}
          </button>
          {paymentError && (
            <p role="alert" className="text-sm text-error">
              {paymentError}
            </p>
          )}
          {paymentNotice && (
            <p role="status" className="text-sm text-on-surface">
              {paymentNotice}
            </p>
          )}
        </div>
      )}

      {order.status === 'PAYMENT_FAILED' && (
        <div className="mt-3 mb-2 space-y-2">
          <p className="font-body-md text-sm text-on-surface-variant">
            This payment attempt did not go through. Please place a new order to complete your purchase.
          </p>
          <Link
            to="/shop"
            className="inline-block border border-primary text-primary py-2 px-5 font-label-caps text-label-caps tracking-widest hover:bg-primary hover:text-on-primary transition-colors"
          >
            Shop again
          </Link>
        </div>
      )}

      {INVOICEABLE_STATUSES.has(order.status) && (
        <div className="invoice-download">
          <button
            type="button"
            className="download-invoice flex items-center gap-2 border border-primary-container text-primary py-2 px-4 font-label-caps tracking-widest hover:bg-primary-container/10 transition-all duration-300 disabled:opacity-50"
            onClick={handleDownloadInvoice}
            disabled={downloadingInvoice}
          >
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">download</span>
            {downloadingInvoice ? 'Downloading…' : 'Download Invoice'}
          </button>
          {invoiceError && (
            <p className="error invoice-error" role="alert">
              {invoiceError}
            </p>
          )}
        </div>
      )}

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
          {order.couponDiscount != null && order.couponDiscount > 0 && (
            <div className="price-row text-primary">
              <dt>{order.couponCode ? `Coupon (${order.couponCode})` : 'Coupon discount'}</dt>
              <dd>-{formatInr(order.couponDiscount)}</dd>
            </div>
          )}
          {order.prepaidDiscount > 0 && (
            <div className="price-row text-primary">
              <dt>Prepaid discount</dt>
              <dd>-{formatInr(order.prepaidDiscount)}</dd>
            </div>
          )}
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
