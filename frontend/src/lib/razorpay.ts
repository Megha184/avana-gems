const CHECKOUT_SRC = 'https://checkout.razorpay.com/v1/checkout.js'

/** Success payload returned by Checkout.js on a completed payment. */
interface RazorpayHandlerResponse {
  razorpay_payment_id: string
  razorpay_order_id: string
  razorpay_signature: string
}

interface RazorpayFailedResponse {
  error?: { code?: string; description?: string }
}

interface RazorpayInstance {
  open(): void
  close(): void
  on(event: 'payment.failed', handler: (response: RazorpayFailedResponse) => void): void
}

interface RazorpayConstructor {
  new (options: Record<string, unknown>): RazorpayInstance
}

declare global {
  interface Window {
    Razorpay?: RazorpayConstructor
  }
}

export type CheckoutErrorCode = 'CHECKOUT_LOAD_FAILED' | 'CHECKOUT_DISMISSED' | 'CHECKOUT_FAILED'

export class CheckoutError extends Error {
  code: CheckoutErrorCode

  constructor(code: CheckoutErrorCode, message: string) {
    super(message)
    this.code = code
  }
}

let checkoutLoader: Promise<void> | null = null

/**
 * Loads Checkout.js from the Razorpay CDN exactly once at runtime.
 * The script is never bundled; concurrent callers share one load.
 */
export function loadCheckout(): Promise<void> {
  if (checkoutLoader) return checkoutLoader
  checkoutLoader = new Promise<void>((resolve, reject) => {
    if (window.Razorpay) {
      resolve()
      return
    }
    const script = document.createElement('script')
    script.src = CHECKOUT_SRC
    script.async = true
    script.onload = () => resolve()
    script.onerror = () => {
      checkoutLoader = null
      script.remove()
      reject(new CheckoutError('CHECKOUT_LOAD_FAILED', 'Could not load the payment library.'))
    }
    document.head.appendChild(script)
  })
  return checkoutLoader
}

export interface CheckoutOptions {
  /** Razorpay public key id — the only key material that ever reaches the browser. */
  keyId: string
  razorpayOrderId: string
  amountPaise: number
  currency: string
  name?: string
  description?: string
  prefill?: { name?: string; email?: string; contact?: string }
}

export interface CheckoutSuccess {
  razorpayPaymentId: string
  razorpayOrderId: string
  razorpaySignature: string
}

/**
 * Opens the Razorpay Checkout modal. Resolves with the payment ids and
 * signature on success; rejects with a CheckoutError when the customer
 * dismisses the modal or the payment fails.
 */
export async function openCheckout(opts: CheckoutOptions): Promise<CheckoutSuccess> {
  await loadCheckout()
  const Razorpay = window.Razorpay
  if (!Razorpay) {
    throw new CheckoutError('CHECKOUT_LOAD_FAILED', 'Payment library is unavailable.')
  }
  return new Promise<CheckoutSuccess>((resolve, reject) => {
    let settled = false
    const rzp = new Razorpay({
      key: opts.keyId,
      order_id: opts.razorpayOrderId,
      amount: opts.amountPaise,
      currency: opts.currency,
      name: opts.name,
      description: opts.description,
      prefill: opts.prefill,
      handler: (response: RazorpayHandlerResponse) => {
        if (settled) return
        settled = true
        resolve({
          razorpayPaymentId: response.razorpay_payment_id,
          razorpayOrderId: response.razorpay_order_id,
          razorpaySignature: response.razorpay_signature,
        })
      },
      modal: {
        ondismiss: () => {
          if (settled) return
          settled = true
          reject(new CheckoutError('CHECKOUT_DISMISSED', 'Payment was cancelled.'))
        },
      },
    })
    rzp.on('payment.failed', (response) => {
      if (settled) return
      settled = true
      rzp.close()
      reject(
        new CheckoutError(
          'CHECKOUT_FAILED',
          response.error?.description ?? 'Payment failed. Please try again.',
        ),
      )
    })
    rzp.open()
  })
}
