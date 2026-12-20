import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  createAddress,
  getGuestQuote,
  getQuote,
  listAddresses,
  placeGuestOrder,
  placeOrder,
  type Address,
  type AddressInput,
  type CheckoutQuote,
  type GuestAddressInput,
  type PaymentMode,
} from '../api/orders'
import { verifyGuestPayment, verifyPayment, type PaymentInit } from '../api/payments'
import { ApiClientError } from '../api/client'
import { AddressForm } from '../components/AddressForm'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../cart/CartContext'
import { formatInr } from '../lib/format'
import { CheckoutError, openCheckout, type CheckoutSuccess } from '../lib/razorpay'

function ensureSentence(text: string): string {
  const trimmed = text.trim()
  if (!trimmed) return 'Payment was not completed.'
  return /[.!?]$/.test(trimmed) ? trimmed : `${trimmed}.`
}

const EMPTY_GUEST_ADDRESS: GuestAddressInput = {
  name: '',
  line1: '',
  line2: '',
  city: '',
  state: '',
  pincode: '',
  phone: '',
}

export function CheckoutPage() {
  const navigate = useNavigate()
  const { user } = useAuth()
  const { cart, refresh, clearGuestCart } = useCart()
  const isGuest = !user
  const [addresses, setAddresses] = useState<Address[]>([])
  const [selectedAddressId, setSelectedAddressId] = useState<number | null>(null)
  const [showAddressForm, setShowAddressForm] = useState(false)
  const [guestEmail, setGuestEmail] = useState('')
  const [guestAddress, setGuestAddress] = useState<GuestAddressInput>(EMPTY_GUEST_ADDRESS)
  const [pendingGuestToken, setPendingGuestToken] = useState<string | null>(null)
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
  const [pendingPrefill, setPendingPrefill] = useState<{ name?: string; email?: string; contact?: string } | undefined>(undefined)
  const [placing, setPlacing] = useState(false)

  useEffect(() => {
    if (isGuest) return
    listAddresses().then((list) => {
      setAddresses(list)
      const preferred = list.find((a) => a.isDefault) ?? list[0]
      if (preferred) setSelectedAddressId(preferred.id)
      setShowAddressForm(list.length === 0)
    })
  }, [isGuest])

  useEffect(() => {
    if (isGuest) {
      const items = (cart?.items ?? []).map((item) => ({ variantId: item.variantId, qty: item.qty }))
      if (items.length === 0) {
        setQuote(null)
        return
      }
      getGuestQuote(items, paymentMode, appliedCoupon ?? undefined)
        .then(setQuote)
        .catch((e) => {
          if (e instanceof ApiClientError) setError(e.message)
          else setError('Could not load price. Please try again.')
        })
      return
    }
    getQuote(paymentMode, appliedCoupon ?? undefined)
      .then(setQuote)
      .catch((e) => {
        if (e instanceof ApiClientError) setError(e.message)
        else setError('Could not load price. Please try again.')
      })
  }, [isGuest, cart?.items, paymentMode, appliedCoupon])

  const isCartEmpty = !cart || cart.items.length === 0

  const handleApplyCoupon = async () => {
    const code = couponInput.trim()
    if (!code) {
      setCouponError('Please enter a coupon code')
      return
    }
    setApplyingCoupon(true)
    setCouponError(null)
    try {
      const requoted = isGuest
        ? await getGuestQuote(
            (cart?.items ?? []).map((item) => ({ variantId: item.variantId, qty: item.qty })),
            paymentMode,
            code,
          )
        : await getQuote(paymentMode, code)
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
  const runOnlinePayment = async (
    payment: PaymentInit,
    prefill?: { name?: string; email?: string; contact?: string },
    guestToken?: string | null,
  ): Promise<boolean> => {
    let success: CheckoutSuccess
    try {
      success = await openCheckout({
        keyId: payment.keyId,
        razorpayOrderId: payment.razorpayOrderId,
        amountPaise: payment.amountPaise,
        currency: payment.currency,
        name: 'Avana Gems',
        prefill,
      })
    } catch (e) {
      // The order stays PENDING_PAYMENT server-side — keep the init fields so
      // the customer can retry the payment without placing a new order.
      setPendingPayment(payment)
      setPendingPrefill(prefill)
      if (guestToken) setPendingGuestToken(guestToken)
      const reason = e instanceof CheckoutError ? e.message : 'Payment was not completed.'
      setError(`${ensureSentence(reason)} Your order is saved and awaiting payment.`)
      return false
    }
    try {
      if (guestToken) {
        await verifyGuestPayment({
          orderId: payment.orderId,
          guestToken,
          razorpayOrderId: success.razorpayOrderId,
          razorpayPaymentId: success.razorpayPaymentId,
          razorpaySignature: success.razorpaySignature,
        })
      } else {
        await verifyPayment({
          razorpayOrderId: success.razorpayOrderId,
          razorpayPaymentId: success.razorpayPaymentId,
          razorpaySignature: success.razorpaySignature,
        })
      }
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

  const validateGuestDetails = (): string | null => {
    const email = guestEmail.trim()
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      return 'Please enter a valid email address.'
    }
    const required: (keyof GuestAddressInput)[] = ['name', 'line1', 'city', 'state', 'pincode', 'phone']
    if (required.some((k) => !String(guestAddress[k] ?? '').trim())) {
      return 'Please fill all required delivery address fields.'
    }
    if (!/^[1-9][0-9]{5}$/.test(guestAddress.pincode.trim())) {
      return 'Please enter a valid 6-digit pincode (it cannot start with 0).'
    }
    if (!/^[0-9]{10}$/.test(guestAddress.phone.trim())) {
      return 'Please enter a valid 10-digit phone number (digits only, no +91 or spaces).'
    }
    return null
  }

  const handlePlaceOrder = async () => {
    if (isCartEmpty) return
    if (isGuest) {
      const validationError = validateGuestDetails()
      if (validationError) {
        setError(validationError)
        return
      }
      setError(null)
      setPendingOrderId(null)
      setPendingPayment(null)
      setPendingGuestToken(null)
      setPlacing(true)
      try {
        const items = (cart?.items ?? []).map((item) => ({ variantId: item.variantId, qty: item.qty }))
        const cleanedAddress: GuestAddressInput = {
          name: guestAddress.name.trim(),
          line1: guestAddress.line1.trim(),
          line2: guestAddress.line2?.trim() || undefined,
          city: guestAddress.city.trim(),
          state: guestAddress.state.trim(),
          pincode: guestAddress.pincode.trim(),
          phone: guestAddress.phone.trim(),
        }
        const email = guestEmail.trim()
        const { order, payment, guestToken } = await placeGuestOrder(
          email,
          cleanedAddress,
          items,
          paymentMode,
          appliedCoupon ?? undefined,
        )
        if (paymentMode === 'ONLINE') {
          if (!payment) {
            setError('Something went wrong starting the payment. Please try again.')
            return
          }
          setPendingOrderId(order.id)
          setPendingGuestToken(guestToken)
          const prefill = {
            name: cleanedAddress.name,
            email,
            contact: cleanedAddress.phone,
          }
          const verified = await runOnlinePayment(payment, prefill, guestToken)
          if (!verified) return
          setPendingPayment(null)
          setPendingPrefill(undefined)
        }
        clearGuestCart?.()
        navigate(`/guest/orders/${order.id}?token=${encodeURIComponent(guestToken)}&placed=1`)
      } catch (e) {
        if (e instanceof ApiClientError) setError(e.message)
        else setError('Something went wrong placing your order.')
      } finally {
        setPlacing(false)
      }
      return
    }
    if (!selectedAddressId) return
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
        const selectedAddress = addresses.find((a) => a.id === selectedAddressId)
        const prefill = {
          name: selectedAddress?.name ?? user?.name,
          email: user?.email,
          contact: selectedAddress?.phone,
        }
        const verified = await runOnlinePayment(payment, prefill)
        if (!verified) {
          // Cart stays intact until payment is confirmed PAID on the server.
          return
        }
        setPendingPayment(null)
        setPendingPrefill(undefined)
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
      const verified = await runOnlinePayment(pendingPayment, pendingPrefill, pendingGuestToken)
      if (!verified) return
      setPendingPayment(null)
      setPendingPrefill(undefined)
      if (isGuest && pendingGuestToken) {
        clearGuestCart?.()
        navigate(`/guest/orders/${pendingPayment.orderId}?token=${encodeURIComponent(pendingGuestToken)}&placed=1`)
        return
      }
      await refresh()
      navigate(`/orders/${pendingPayment.orderId}?placed=1`)
    } finally {
      setPlacing(false)
    }
  }

  const breakdown = quote?.breakdown

  const guestInputCls =
    'rounded-lg border border-outline-variant bg-pearl-white px-3 py-2 font-body-md text-body-md text-on-surface placeholder:text-on-surface-variant/45 focus:border-primary focus:ring-1 focus:ring-primary outline-none w-full'
  const guestLabelCls = 'flex flex-col gap-1 font-label-caps text-label-caps text-on-surface-variant'
  const orderLinkHref =
    pendingOrderId !== null
      ? isGuest && pendingGuestToken
        ? `/guest/orders/${pendingOrderId}?token=${encodeURIComponent(pendingGuestToken)}`
        : `/orders/${pendingOrderId}`
      : null

  return (
    <section className="checkout-page max-w-2xl mx-auto px-margin-mobile md:px-margin-desktop py-16 [&_.checkout-section]:border-b [&_.checkout-section]:border-outline-variant/40 [&_.checkout-section]:py-6 [&_h2]:font-headline-md [&_h2]:text-headline-md [&_h2]:text-on-surface [&_h2]:mb-4 [&_.price-row]:flex [&_.price-row]:justify-between [&_.price-row]:py-1 [&_.price-row-total]:border-t [&_.price-row-total]:border-outline-variant/40 [&_.price-row-total]:mt-2 [&_.price-row-total]:pt-2 [&_.price-row-total]:font-bold [&_.address-list]:list-none [&_.address-list]:p-0">
      <h1 className="font-headline-lg text-headline-lg text-on-surface mb-4">Checkout</h1>

      {isGuest && (
        <p className="mb-6 rounded-lg border border-outline-variant/50 bg-surface-container-low px-4 py-3 font-body-md text-sm text-on-surface-variant">
          Checking out as a guest. Already have an account?{' '}
          <Link to="/login?redirect=/checkout" className="text-primary underline underline-offset-4 hover:opacity-70">
            Sign in
          </Link>
        </p>
      )}

      {isGuest && (
        <div className="checkout-section">
          <h2>Contact email</h2>
          <label className={guestLabelCls}>
            Email address
            <input
              type="email"
              autoComplete="email"
              className={guestInputCls}
              value={guestEmail}
              onChange={(e) => setGuestEmail(e.target.value)}
              placeholder="you@example.com"
              required
            />
          </label>
        </div>
      )}

      <div className="checkout-section">
        <h2>Delivery address</h2>
        {isGuest ? (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <label className={`${guestLabelCls} sm:col-span-2`}>
              Full name
              <input
                className={guestInputCls}
                autoComplete="name"
                value={guestAddress.name}
                onChange={(e) => setGuestAddress((prev) => ({ ...prev, name: e.target.value }))}
                required
              />
            </label>
            <label className={`${guestLabelCls} sm:col-span-2`}>
              Address line 1
              <input
                className={guestInputCls}
                autoComplete="address-line1"
                value={guestAddress.line1}
                onChange={(e) => setGuestAddress((prev) => ({ ...prev, line1: e.target.value }))}
                required
              />
            </label>
            <label className={`${guestLabelCls} sm:col-span-2`}>
              Address line 2 (optional)
              <input
                className={guestInputCls}
                autoComplete="address-line2"
                value={guestAddress.line2 ?? ''}
                onChange={(e) => setGuestAddress((prev) => ({ ...prev, line2: e.target.value }))}
              />
            </label>
            <label className={guestLabelCls}>
              City
              <input
                className={guestInputCls}
                autoComplete="address-level2"
                value={guestAddress.city}
                onChange={(e) => setGuestAddress((prev) => ({ ...prev, city: e.target.value }))}
                required
              />
            </label>
            <label className={guestLabelCls}>
              State
              <input
                className={guestInputCls}
                autoComplete="address-level1"
                value={guestAddress.state}
                onChange={(e) => setGuestAddress((prev) => ({ ...prev, state: e.target.value }))}
                required
              />
            </label>
            <label className={guestLabelCls}>
              Pincode
              <input
                className={guestInputCls}
                inputMode="numeric"
                maxLength={6}
                autoComplete="postal-code"
                placeholder="e.g. 411001"
                value={guestAddress.pincode}
                onChange={(e) => setGuestAddress((prev) => ({ ...prev, pincode: e.target.value }))}
                required
              />
            </label>
            <label className={guestLabelCls}>
              Phone
              <input
                className={guestInputCls}
                type="tel"
                inputMode="numeric"
                maxLength={10}
                autoComplete="tel"
                placeholder="10-digit mobile number"
                value={guestAddress.phone}
                onChange={(e) => setGuestAddress((prev) => ({ ...prev, phone: e.target.value }))}
                required
              />
            </label>
          </div>
        ) : (
          <>
        {addresses.length > 0 && (
          <ul className="address-list flex flex-col gap-3">
            {addresses.map((addr) => (
              <li key={addr.id}>
                <label
                  className={`flex gap-3 items-start rounded-xl border p-4 cursor-pointer transition-colors ${
                    selectedAddressId === addr.id
                      ? 'border-primary bg-primary-fixed/20'
                      : 'border-outline-variant hover:border-primary/50'
                  }`}
                >
                  <input
                    type="radio"
                    name="address"
                    className="mt-1"
                    checked={selectedAddressId === addr.id}
                    onChange={() => setSelectedAddressId(addr.id)}
                  />
                  <span className="font-body-md text-body-md text-on-surface">
                    <strong className="font-semibold">{addr.name}</strong>
                    {addr.isDefault && (
                      <span className="ml-2 text-[10px] font-label-caps text-primary bg-primary-fixed/50 px-2 py-0.5 rounded-full">
                        DEFAULT
                      </span>
                    )}
                    <br />
                    {addr.line1}
                    {addr.line2 ? `, ${addr.line2}` : ''}, {addr.city}, {addr.state} - {addr.pincode}
                    <br />
                    <span className="text-on-surface-variant">{addr.phone}</span>
                  </span>
                </label>
              </li>
            ))}
          </ul>
        )}
        {!showAddressForm && (
          <button
            type="button"
            onClick={() => setShowAddressForm(true)}
            className="mt-3 font-label-caps text-label-caps text-primary underline underline-offset-4 hover:opacity-70"
          >
            + Add new address
          </button>
        )}
        {showAddressForm && (
          <AddressForm
            onSubmit={handleAddAddress}
            onCancel={addresses.length > 0 ? () => setShowAddressForm(false) : undefined}
          />
        )}
          </>
        )}
      </div>

      <div className="checkout-section">
        <h2>Payment</h2>
        <div className="grid sm:grid-cols-2 gap-3">
          <label
            className={`flex gap-3 items-start rounded-xl border p-4 cursor-pointer transition-colors ${
              paymentMode === 'COD' ? 'border-primary bg-primary-fixed/20' : 'border-outline-variant hover:border-primary/50'
            }`}
          >
            <input type="radio" name="paymentMode" className="mt-1" checked={paymentMode === 'COD'} onChange={() => setPaymentMode('COD')} />
            <span>
              <span className="block font-headline-md text-base text-on-surface">Cash on Delivery</span>
              <span className="block font-body-md text-sm text-on-surface-variant mt-1">
                Pay when it arrives. A small ₹50 handling fee applies.
              </span>
            </span>
          </label>
          <label
            className={`flex gap-3 items-start rounded-xl border p-4 cursor-pointer transition-colors ${
              paymentMode === 'ONLINE' ? 'border-primary bg-primary-fixed/20' : 'border-outline-variant hover:border-primary/50'
            }`}
          >
            <input type="radio" name="paymentMode" aria-label="Online Payment" className="mt-1" checked={paymentMode === 'ONLINE'} onChange={() => setPaymentMode('ONLINE')} />
            <span>
              <span className="block font-headline-md text-base text-on-surface">Pay Online</span>
              <span className="block font-body-md text-sm text-on-surface-variant mt-1">
                UPI / card / netbanking — enjoy a 5% prepaid discount.
              </span>
            </span>
          </label>
        </div>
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
                onChange={(e) => {
                  setCouponInput(e.target.value)
                  if (couponError) setCouponError(null)
                }}
                placeholder="Enter coupon code"
              />
            </label>
            <button
              type="button"
              onClick={handleApplyCoupon}
              disabled={applyingCoupon}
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
        <div
          className="error mt-6 rounded-lg border border-error/30 bg-error-container/60 px-4 py-3 text-sm text-on-error-container space-y-1"
          role="alert"
        >
          <p>{error}</p>
          {orderLinkHref !== null && (
            <p>
              <Link to={orderLinkHref} className="font-semibold underline underline-offset-4">
                View your order
              </Link>
            </p>
          )}
        </div>
      )}

      {pendingPayment !== null ? (
        <button
          type="button"
          className="retry-payment mt-6 w-full rounded-full bg-primary px-10 py-4 font-label-caps text-label-caps text-on-primary shadow-sm transition-transform active:scale-[0.98] hover:opacity-95 disabled:opacity-40 disabled:cursor-not-allowed"
          onClick={handleRetryPayment}
          disabled={placing}
        >
          {placing ? 'Processing payment…' : 'Retry payment'}
        </button>
      ) : (
        <button
          type="button"
          className="mt-8 w-full rounded-full bg-primary px-10 py-4 font-label-caps text-label-caps text-on-primary shadow-sm transition-transform active:scale-[0.98] hover:opacity-95 disabled:opacity-40 disabled:cursor-not-allowed"
          onClick={handlePlaceOrder}
          disabled={
            (!isGuest && !selectedAddressId) ||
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
      )}
    </section>
  )
}
