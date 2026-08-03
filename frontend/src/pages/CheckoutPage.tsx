import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  createAddress,
  getQuote,
  listAddresses,
  placeOrder,
  type Address,
  type AddressInput,
  type CheckoutQuote,
  type PaymentMode,
} from '../api/orders'
import { verifyPayment, type PaymentInit } from '../api/payments'
import { ApiClientError } from '../api/client'
import { AddressForm } from '../components/AddressForm'
import { useCart } from '../cart/CartContext'
import { formatInr } from '../lib/format'
import { CheckoutError, openCheckout, type CheckoutSuccess } from '../lib/razorpay'

export function CheckoutPage() {
  const navigate = useNavigate()
  const { cart, refresh } = useCart()
  const [addresses, setAddresses] = useState<Address[]>([])
  const [selectedAddressId, setSelectedAddressId] = useState<number | null>(null)
  const [showAddressForm, setShowAddressForm] = useState(false)
  const [quote, setQuote] = useState<CheckoutQuote | null>(null)
  const [paymentMode, setPaymentMode] = useState<PaymentMode>('COD')
  const [couponInput, setCouponInput] = useState('')
  const [appliedCoupon, setAppliedCoupon] = useState<string | null>(null)
  const [couponError, setCouponError] = useState<string | null>(null)
  const [applyingCoupon, setApplyingCoupon] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [pendingOrderId, setPendingOrderId] = useState<number | null>(null)
  // Set when the Razorpay modal was dismissed/failed — the order already exists
  // as PENDING_PAYMENT, so we keep the init fields to re-open checkout on retry.
  const [pendingPayment, setPendingPayment] = useState<PaymentInit | null>(null)
  const [placing, setPlacing] = useState(false)

  useEffect(() => {
    listAddresses().then((list) => {
      setAddresses(list)
      const preferred = list.find((a) => a.isDefault) ?? list[0]
      if (preferred) setSelectedAddressId(preferred.id)
      setShowAddressForm(list.length === 0)
    })
  }, [])

  useEffect(() => {
    getQuote(paymentMode, appliedCoupon ?? undefined)
      .then(setQuote)
      .catch((e) => {
        if (e instanceof ApiClientError) setError(e.message)
        else setError('Could not load price. Please try again.')
      })
  }, [paymentMode, appliedCoupon])

  const isCartEmpty = !cart || cart.items.length === 0

  const handleApplyCoupon = async () => {
    const code = couponInput.trim()
    if (!code) return
    setApplyingCoupon(true)
    setCouponError(null)
    try {
      const requoted = await getQuote(paymentMode, code)
      setQuote(requoted)
      setAppliedCoupon(code)
    } catch (e) {
      if (e instanceof ApiClientError) setCouponError(e.message)
      else setCouponError('Could not apply this coupon. Please try again.')
    } finally {
      setApplyingCoupon(false)
    }
  }

  const handleRemoveCoupon = async () => {
    setCouponError(null)
    setCouponInput('')
    setAppliedCoupon(null)
  }

  const handleAddAddress = async (input: AddressInput) => {
    const created = await createAddress(input)
    const list = await listAddresses()
    setAddresses(list)
    setSelectedAddressId(created.id)
    setShowAddressForm(false)
  }

  /**
   * Opens the Razorpay modal and verifies the payment. Returns true when the
   * payment was made and provisionally verified; on failure sets the error
   * state and returns false, keeping the order re-payable where possible.
   */
  const runOnlinePayment = async (payment: PaymentInit): Promise<boolean> => {
    let success: CheckoutSuccess
    try {
      success = await openCheckout({
        keyId: payment.keyId,
        razorpayOrderId: payment.razorpayOrderId,
        amountPaise: payment.amountPaise,
        currency: payment.currency,
        name: 'Avna Gems',
      })
    } catch (e) {
      // The order stays PENDING_PAYMENT server-side — keep the init fields so
      // the customer can retry the payment without placing a new order.
      setPendingPayment(payment)
      const reason = e instanceof CheckoutError ? e.message : 'Payment was not completed.'
      setError(`${reason} Your order is saved and awaiting payment.`)
      return false
    }
    try {
      await verifyPayment({
        razorpayOrderId: success.razorpayOrderId,
        razorpayPaymentId: success.razorpayPaymentId,
        razorpaySignature: success.razorpaySignature,
      })
    } catch {
      // Verification is provisional — the webhook remains the source of truth,
      // so don't claim the payment finally failed (and don't offer to re-pay).
      setPendingPayment(null)
      setError(
        "We couldn't confirm your payment yet. If you were charged, your order will be confirmed automatically — check your orders for updates.",
      )
      return false
    }
    return true
  }

  const handlePlaceOrder = async () => {
    if (!selectedAddressId || isCartEmpty) return
    setError(null)
    setPendingOrderId(null)
    setPendingPayment(null)
    setPlacing(true)
    try {
      const { order, payment } = appliedCoupon
        ? await placeOrder(selectedAddressId, paymentMode, appliedCoupon)
        : await placeOrder(selectedAddressId, paymentMode)
      if (paymentMode === 'ONLINE') {
        if (!payment) {
          setError('Something went wrong starting the payment. Please try again.')
          return
        }
        setPendingOrderId(order.id)
        const verified = await runOnlinePayment(payment)
        if (!verified) {
          // The order was created and the cart cleared server-side — reflect that.
          await refresh()
          return
        }
        setPendingPayment(null)
      }
      await refresh()
      navigate(`/orders/${order.id}?placed=1`)
    } catch (e) {
      if (e instanceof ApiClientError) setError(e.message)
      else setError('Something went wrong placing your order.')
    } finally {
      setPlacing(false)
    }
  }

  /** Re-opens Razorpay checkout with the same init fields for the pending order. */
  const handleRetryPayment = async () => {
    if (!pendingPayment) return
    setError(null)
    setPlacing(true)
    try {
      const verified = await runOnlinePayment(pendingPayment)
      if (!verified) return
      setPendingPayment(null)
      await refresh()
      navigate(`/orders/${pendingPayment.orderId}?placed=1`)
    } finally {
      setPlacing(false)
    }
  }

  const breakdown = quote?.breakdown

  return (
    <section className="checkout-page">
      <h1>Checkout</h1>

      <div className="checkout-section">
        <h2>Delivery address</h2>
        {addresses.length > 0 && (
          <ul className="address-list">
            {addresses.map((addr) => (
              <li key={addr.id}>
                <label>
                  <input
                    type="radio"
                    name="address"
                    checked={selectedAddressId === addr.id}
                    onChange={() => setSelectedAddressId(addr.id)}
                  />
                  {addr.name}, {addr.line1}
                  {addr.line2 ? `, ${addr.line2}` : ''}, {addr.city}, {addr.state} - {addr.pincode}
                  {' '}({addr.phone})
                </label>
              </li>
            ))}
          </ul>
        )}
        {!showAddressForm && (
          <button type="button" onClick={() => setShowAddressForm(true)}>
            Add new address
          </button>
        )}
        {showAddressForm && (
          <AddressForm
            onSubmit={handleAddAddress}
            onCancel={addresses.length > 0 ? () => setShowAddressForm(false) : undefined}
          />
        )}
      </div>

      <div className="checkout-section">
        <h2>Payment</h2>
        <label>
          <input
            type="radio"
            name="paymentMode"
            checked={paymentMode === 'COD'}
            onChange={() => setPaymentMode('COD')}
          />
          Cash on Delivery (COD)
        </label>
        <label>
          <input
            type="radio"
            name="paymentMode"
            checked={paymentMode === 'ONLINE'}
            onChange={() => setPaymentMode('ONLINE')}
          />
          Online payment
        </label>
      </div>

      <div className="checkout-section">
        <h2>Coupon</h2>
        {appliedCoupon ? (
          <p className="coupon-applied">
            Coupon <strong>{appliedCoupon}</strong> applied.{' '}
            <button type="button" onClick={handleRemoveCoupon}>
              Remove
            </button>
          </p>
        ) : (
          <div className="coupon-input-row">
            <label>
              Coupon code
              <input
                type="text"
                value={couponInput}
                onChange={(e) => setCouponInput(e.target.value)}
                placeholder="Enter coupon code"
              />
            </label>
            <button
              type="button"
              onClick={handleApplyCoupon}
              disabled={applyingCoupon || !couponInput.trim()}
            >
              {applyingCoupon ? 'Applying…' : 'Apply'}
            </button>
          </div>
        )}
        {couponError && (
          <p className="error coupon-error" role="alert">
            {couponError}
          </p>
        )}
      </div>

      <div className="checkout-section">
        <h2>Order summary</h2>
        {breakdown ? (
          <dl className="price-summary">
            <div className="price-row">
              <dt>Subtotal</dt>
              <dd>{formatInr(breakdown.subtotal)}</dd>
            </div>
            <div className="price-row">
              <dt>GST (incl.)</dt>
              <dd>{formatInr(breakdown.gstAmount)}</dd>
            </div>
            {breakdown.prepaidDiscount > 0 && (
              <div className="price-row">
                <dt>Prepaid discount</dt>
                <dd>-{formatInr(breakdown.prepaidDiscount)}</dd>
              </div>
            )}
            {appliedCoupon && breakdown.couponDiscount > 0 && (
              <div className="price-row">
                <dt>Coupon ({appliedCoupon})</dt>
                <dd>-{formatInr(breakdown.couponDiscount)}</dd>
              </div>
            )}
            {paymentMode === 'COD' && (
              <div className="price-row">
                <dt>COD fee</dt>
                <dd>{formatInr(breakdown.codFee)}</dd>
              </div>
            )}
            <div className="price-row price-row-total">
              <dt>Total</dt>
              <dd>{formatInr(breakdown.total)}</dd>
            </div>
          </dl>
        ) : (
          <p>Loading price…</p>
        )}
        {paymentMode === 'COD' && breakdown?.codAllowed === false && (
          <p className="cod-not-allowed">Cash on delivery isn't available for this order value.</p>
        )}
      </div>

      {error && (
        <p className="error" role="alert">
          {error}
          {pendingOrderId !== null && (
            <>
              {' '}
              <Link to={`/orders/${pendingOrderId}`}>View your order</Link>
            </>
          )}
        </p>
      )}

      {pendingPayment !== null && (
        <button
          type="button"
          className="retry-payment"
          onClick={handleRetryPayment}
          disabled={placing}
        >
          Retry payment
        </button>
      )}

      <button
        type="button"
        className="buy-now"
        onClick={handlePlaceOrder}
        disabled={
          !selectedAddressId ||
          isCartEmpty ||
          placing ||
          (paymentMode === 'COD' && breakdown?.codAllowed === false)
        }
      >
        {paymentMode === 'ONLINE'
          ? placing
            ? 'Processing payment…'
            : 'Pay now'
          : placing
            ? 'Placing order…'
            : 'Place order (COD)'}
      </button>
    </section>
  )
}
