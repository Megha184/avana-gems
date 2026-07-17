import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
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
import { ApiClientError } from '../api/client'
import { AddressForm } from '../components/AddressForm'
import { useCart } from '../cart/CartContext'
import { formatInr } from '../lib/format'

export function CheckoutPage() {
  const navigate = useNavigate()
  const { cart, refresh } = useCart()
  const [addresses, setAddresses] = useState<Address[]>([])
  const [selectedAddressId, setSelectedAddressId] = useState<number | null>(null)
  const [showAddressForm, setShowAddressForm] = useState(false)
  const [quote, setQuote] = useState<CheckoutQuote | null>(null)
  const paymentMode: PaymentMode = 'COD'
  const [error, setError] = useState<string | null>(null)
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
    getQuote(paymentMode)
      .then(setQuote)
      .catch((e) => {
        if (e instanceof ApiClientError) setError(e.message)
        else setError('Could not load price. Please try again.')
      })
  }, [paymentMode])

  const isCartEmpty = !cart || cart.items.length === 0

  const handleAddAddress = async (input: AddressInput) => {
    const created = await createAddress(input)
    const list = await listAddresses()
    setAddresses(list)
    setSelectedAddressId(created.id)
    setShowAddressForm(false)
  }

  const handlePlaceOrder = async () => {
    if (!selectedAddressId || isCartEmpty) return
    setError(null)
    setPlacing(true)
    try {
      const order = await placeOrder(selectedAddressId, 'COD')
      await refresh()
      navigate(`/orders/${order.id}?placed=1`)
    } catch (e) {
      if (e instanceof ApiClientError) setError(e.message)
      else setError('Something went wrong placing your order.')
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
          <input type="radio" name="paymentMode" checked readOnly />
          Cash on Delivery (COD)
        </label>
        <label>
          <input type="radio" name="paymentMode" disabled aria-label="Online payment" />
          Online payment
          <span className="coming-soon"> (Coming soon)</span>
        </label>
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
            <div className="price-row">
              <dt>COD fee</dt>
              <dd>{formatInr(breakdown.codFee)}</dd>
            </div>
            <div className="price-row price-row-total">
              <dt>Total</dt>
              <dd>{formatInr(breakdown.total)}</dd>
            </div>
          </dl>
        ) : (
          <p>Loading price…</p>
        )}
        {breakdown?.codAllowed === false && (
          <p className="cod-not-allowed">Cash on delivery isn't available for this order value.</p>
        )}
      </div>

      {error && <p className="error">{error}</p>}

      <button
        type="button"
        className="buy-now"
        onClick={handlePlaceOrder}
        disabled={!selectedAddressId || isCartEmpty || placing || breakdown?.codAllowed === false}
      >
        {placing ? 'Placing order…' : 'Place order (COD)'}
      </button>
    </section>
  )
}
