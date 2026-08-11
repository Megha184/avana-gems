// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { CheckoutSuccess } from './razorpay'

interface FakeRzpOptions {
  key: string
  order_id: string
  amount: number
  currency: string
  handler: (response: {
    razorpay_payment_id: string
    razorpay_order_id: string
    razorpay_signature: string
  }) => void
  modal: { ondismiss: () => void }
}

class FakeRazorpay {
  static instances: FakeRazorpay[] = []
  options: FakeRzpOptions
  opened = false
  closed = false
  listeners: Record<string, (response: unknown) => void> = {}

  constructor(options: FakeRzpOptions) {
    this.options = options
    FakeRazorpay.instances.push(this)
  }

  open() {
    this.opened = true
  }

  close() {
    this.closed = true
  }

  on(event: string, handler: (response: unknown) => void) {
    this.listeners[event] = handler
  }
}

// Module state (the once-only loader) must be reset between tests.
async function importFresh() {
  vi.resetModules()
  return import('./razorpay')
}

const opts = {
  keyId: 'rzp_test_key',
  razorpayOrderId: 'order_abc',
  amountPaise: 107900,
  currency: 'INR',
}

beforeEach(() => {
  FakeRazorpay.instances = []
  delete (window as any).Razorpay
})

afterEach(() => {
  document.head.querySelectorAll('script').forEach((s) => s.remove())
  delete (window as any).Razorpay
})

describe('loadCheckout', () => {
  it('injects the CDN script exactly once for concurrent calls', async () => {
    const razorpay = await importFresh()
    const first = razorpay.loadCheckout()
    const second = razorpay.loadCheckout()

    const scripts = document.head.querySelectorAll(
      'script[src="https://checkout.razorpay.com/v1/checkout.js"]',
    )
    expect(scripts).toHaveLength(1)

    ;(window as any).Razorpay = FakeRazorpay
    scripts[0].dispatchEvent(new Event('load'))
    await expect(first).resolves.toBeUndefined()
    await expect(second).resolves.toBeUndefined()
  })

  it('does not inject a second script after a successful load', async () => {
    const razorpay = await importFresh()
    const first = razorpay.loadCheckout()
    const script = document.head.querySelector('script')!
    ;(window as any).Razorpay = FakeRazorpay
    script.dispatchEvent(new Event('load'))
    await first

    await razorpay.loadCheckout()
    expect(document.head.querySelectorAll('script')).toHaveLength(1)
  })

  it('rejects with CHECKOUT_LOAD_FAILED when the script fails to load', async () => {
    const razorpay = await importFresh()
    const loading = razorpay.loadCheckout()
    const script = document.head.querySelector('script')!
    script.dispatchEvent(new Event('error'))
    await expect(loading).rejects.toMatchObject({ code: 'CHECKOUT_LOAD_FAILED' })
  })
})

describe('openCheckout', () => {
  it('opens the modal with the public key id and razorpay order id', async () => {
    ;(window as any).Razorpay = FakeRazorpay
    const razorpay = await importFresh()

    const pending = razorpay.openCheckout(opts)
    await vi.waitFor(() => expect(FakeRazorpay.instances).toHaveLength(1))
    const instance = FakeRazorpay.instances[0]
    expect(instance.opened).toBe(true)
    expect(instance.options.key).toBe('rzp_test_key')
    expect(instance.options.order_id).toBe('order_abc')
    expect(instance.options.amount).toBe(107900)
    expect(instance.options.currency).toBe('INR')

    instance.options.handler({
      razorpay_payment_id: 'pay_1',
      razorpay_order_id: 'order_abc',
      razorpay_signature: 'sig_1',
    })
    const success: CheckoutSuccess = await pending
    expect(success).toEqual({
      razorpayPaymentId: 'pay_1',
      razorpayOrderId: 'order_abc',
      razorpaySignature: 'sig_1',
    })
  })

  it('rejects with CHECKOUT_DISMISSED when the customer closes the modal', async () => {
    ;(window as any).Razorpay = FakeRazorpay
    const razorpay = await importFresh()

    const pending = razorpay.openCheckout(opts)
    await vi.waitFor(() => expect(FakeRazorpay.instances).toHaveLength(1))
    FakeRazorpay.instances[0].options.modal.ondismiss()
    await expect(pending).rejects.toMatchObject({ code: 'CHECKOUT_DISMISSED' })
  })

  it('rejects with CHECKOUT_FAILED and closes the modal when the payment fails', async () => {
    ;(window as any).Razorpay = FakeRazorpay
    const razorpay = await importFresh()

    const pending = razorpay.openCheckout(opts)
    await vi.waitFor(() => expect(FakeRazorpay.instances).toHaveLength(1))
    const instance = FakeRazorpay.instances[0]
    instance.listeners['payment.failed']({ error: { description: 'card declined' } })
    await expect(pending).rejects.toMatchObject({
      code: 'CHECKOUT_FAILED',
      message: 'card declined',
    })
    expect(instance.closed).toBe(true)
  })
})
