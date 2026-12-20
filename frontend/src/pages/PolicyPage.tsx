import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api, ApiClientError } from '../api/client'

export type PolicyKey = 'shipping-returns' | 'privacy' | 'terms' | 'contact'

interface PolicySection {
  heading: string
  paragraphs: string[]
}

interface PolicyDocument {
  eyebrow: string
  title: string
  subtitle: string
  sections: PolicySection[]
}

const POLICIES: Record<PolicyKey, PolicyDocument> = {
  'shipping-returns': {
    eyebrow: 'Orders & Delivery',
    title: 'Shipping, Returns & Refunds',
    subtitle:
      'Every Avana Gems piece is cleansed, inspected, and packed with care before leaving our studio.',
    sections: [
      {
        heading: 'Order Processing & Dispatch',
        paragraphs: [
          'Orders are processed and dispatched within 1–2 business days (Monday through Saturday, excluding public holidays).',
          'Once your order is shipped, you will receive tracking details via email and in your Avana Gems order history.',
        ],
      },
      {
        heading: 'Delivery Timelines & Shipping Charges',
        paragraphs: [
          'Standard domestic delivery across India typically takes 3–7 business days depending on your PIN code.',
          'Cash on Delivery (COD) orders carry a ₹50 handling fee where eligible. Online prepaid orders qualify for our prepaid discount as shown at checkout.',
        ],
      },
      {
        heading: 'Cancellations',
        paragraphs: [
          'You may request an order cancellation before it is dispatched by emailing avanagems@gmail.com with your order number.',
          'Once an order has been shipped, it cannot be cancelled, though it remains eligible for return under the policy below.',
        ],
      },
      {
        heading: 'Returns & Refunds',
        paragraphs: [
          'If you receive a damaged, defective, or incorrect item, please contact us within 7 days of delivery at avanagems@gmail.com with your order number and clear photos of the product and packaging.',
          'Approved returns are picked up or replaced at no additional cost. Refunds for prepaid orders are processed back to the original payment method within 5–7 business days after inspection.',
        ],
      },
    ],
  },
  privacy: {
    eyebrow: 'Your Trust & Data',
    title: 'Privacy Policy',
    subtitle:
      'We respect your privacy and collect only the information needed to fulfill your orders and support your experience.',
    sections: [
      {
        heading: 'Information We Collect',
        paragraphs: [
          'When you create an account or place an order, we collect your name, email address, phone number, and delivery address.',
          'Online payments are processed securely by Razorpay. Avana Gems never stores your card number, CVV, UPI PIN, or netbanking credentials on our servers.',
        ],
      },
      {
        heading: 'How We Use Your Information',
        paragraphs: [
          'We use your information strictly to process and deliver orders, generate GST invoices, provide customer support, and send order status updates.',
          'We do not sell, rent, or trade your personal information to third parties.',
        ],
      },
      {
        heading: 'Security & Data Retention',
        paragraphs: [
          'All traffic on avanagems.com is encrypted in transit via HTTPS/TLS. Account passwords are stored using one-way cryptographic hashing.',
          'You may request updates or deletion of your account information at any time by writing to avanagems@gmail.com.',
        ],
      },
    ],
  },
  terms: {
    eyebrow: 'Store Guidelines',
    title: 'Terms & Conditions',
    subtitle:
      'By accessing avanagems.com or placing an order with Avana Gems, you agree to the following terms.',
    sections: [
      {
        heading: 'Products & Natural Variations',
        paragraphs: [
          'All gemstones and crystals offered by Avana Gems are natural stones. Slight variations in colour, pattern, inclusions, and size are inherent to authentic natural gemstones.',
          'Crystal healing and metaphysical descriptions are shared for traditional and spiritual inspiration and are not a substitute for medical or professional advice.',
        ],
      },
      {
        heading: 'Pricing & Payments',
        paragraphs: [
          'All product prices are listed in Indian Rupees (INR / ₹) and are inclusive of applicable taxes as detailed on your checkout summary and invoice.',
          'We accept online payments (UPI, Cards, NetBanking) via Razorpay as well as Cash on Delivery (COD) within applicable order limits.',
        ],
      },
      {
        heading: 'Orders & Governing Law',
        paragraphs: [
          'Avana Gems reserves the right to cancel or refuse an order in case of pricing errors, stock unavailability, or suspected fraudulent activity; any prepaid amount for a cancelled order is refunded in full.',
          'These terms are governed by the laws of India, and any disputes shall be subject to the jurisdiction of Indian courts.',
        ],
      },
    ],
  },
  contact: {
    eyebrow: 'Get in Touch',
    title: 'Contact Us',
    subtitle:
      'Questions about a gemstone, an existing order, or custom sizing? Our sanctuary team is happy to help.',
    sections: [
      {
        heading: 'Customer Support',
        paragraphs: [
          'Email: avanagems@gmail.com',
          'Support Hours: Monday to Saturday, 10:00 AM – 6:30 PM IST. We aim to respond to all messages within 24 business hours.',
        ],
      },
      {
        heading: 'Order & Return Inquiries',
        paragraphs: [
          'Please include your Order Number (available in your Orders page) when writing about shipping updates, cancellations, or returns so we can assist you faster.',
        ],
      },
      {
        heading: 'Business Identity',
        paragraphs: [
          'Brand: Avana Gems',
          'Website: https://avanagems.com',
        ],
      },
    ],
  },
}

function ContactForm() {
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [orderRef, setOrderRef] = useState('')
  const [message, setMessage] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setSuccess(null)
    if (!name.trim() || !email.trim() || !message.trim()) {
      setError('Please enter your name, email, and message.')
      return
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setError('Please enter a valid email address.')
      return
    }
    setSubmitting(true)
    try {
      const res = await api<{ received: boolean; message: string }>('/api/contact', {
        method: 'POST',
        body: {
          name: name.trim(),
          email: email.trim(),
          orderRef: orderRef.trim() || undefined,
          message: message.trim(),
        },
      })
      setSuccess(res.message)
      setName('')
      setEmail('')
      setOrderRef('')
      setMessage('')
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Could not send your message right now. Please email avanagems@gmail.com.')
    } finally {
      setSubmitting(false)
    }
  }

  const inputCls =
    'rounded-lg border border-outline-variant bg-pearl-white px-4 py-3 font-body-md text-body-md text-on-surface placeholder:text-on-surface-variant/45 focus:border-primary focus:ring-1 focus:ring-primary outline-none w-full'
  const labelCls = 'flex flex-col gap-1.5 font-label-caps text-label-caps text-on-surface-variant'

  return (
    <form onSubmit={handleSubmit} noValidate className="mt-8 rounded-xl border border-outline-variant/40 bg-white p-6 sm:p-8 space-y-5">
      <h2 className="font-headline-md text-headline-md text-on-surface">Send us a message</h2>
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        <label className={labelCls}>
          Name
          <input className={inputCls} autoComplete="name" value={name} onChange={(e) => setName(e.target.value)} required />
        </label>
        <label className={labelCls}>
          Email
          <input className={inputCls} type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
        </label>
      </div>
      <label className={labelCls}>
        Order Number (optional)
        <input className={inputCls} placeholder="e.g. #42" value={orderRef} onChange={(e) => setOrderRef(e.target.value)} maxLength={40} />
      </label>
      <label className={labelCls}>
        Message
        <textarea className={inputCls} rows={5} value={message} onChange={(e) => setMessage(e.target.value)} maxLength={2000} required />
      </label>
      {error && (
        <p role="alert" className="rounded-lg bg-error-container px-4 py-3 text-sm text-on-error-container">
          {error}
        </p>
      )}
      {success && (
        <p role="status" className="rounded-lg border border-emerald-accent/40 bg-emerald-accent/10 px-4 py-3 text-sm text-on-surface">
          {success}
        </p>
      )}
      <button
        type="submit"
        disabled={submitting}
        className="rounded-full bg-primary px-8 py-3.5 font-label-caps text-label-caps text-on-primary shadow-sm hover:opacity-95 disabled:opacity-50"
      >
        {submitting ? 'Sending…' : 'Send Message'}
      </button>
    </form>
  )
}

/** Renders legal, shipping/refund, privacy, and contact pages for storefront & payment compliance. */
export function PolicyPage({ policy }: { policy: PolicyKey }) {
  const doc = POLICIES[policy]

  return (
    <div className="bg-cream-bg text-on-surface min-h-[70vh]">
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop max-w-4xl mx-auto">
        <div className="space-y-4 pb-10 border-b border-outline-variant/20">
          <span className="font-label-caps text-label-caps tracking-[0.3em] text-primary uppercase block">
            {doc.eyebrow}
          </span>
          <h1 className="font-display-lg text-display-lg text-on-surface">{doc.title}</h1>
          <p className="font-body-lg text-body-lg text-secondary leading-relaxed">
            {doc.subtitle}
          </p>
        </div>

        <div className="divide-y divide-outline-variant/15">
          {doc.sections.map((section) => (
            <div key={section.heading} className="py-8 space-y-3">
              <h2 className="font-headline-md text-headline-md text-on-surface">
                {section.heading}
              </h2>
              {section.paragraphs.map((paragraph) => (
                <p
                  key={paragraph}
                  className="font-body-lg text-body-lg text-on-surface-variant leading-relaxed"
                >
                  {paragraph}
                </p>
              ))}
            </div>
          ))}
        </div>

        {policy === 'contact' && <ContactForm />}

        <div className="pt-8 border-t border-outline-variant/20 flex flex-wrap gap-6 font-label-caps text-label-caps text-primary">
          <Link to="/shop" className="hover:underline underline-offset-4">
            Explore the Shop
          </Link>
          <Link to="/shipping-returns" className="hover:underline underline-offset-4">
            Shipping &amp; Returns
          </Link>
          <Link to="/privacy" className="hover:underline underline-offset-4">
            Privacy Policy
          </Link>
          <Link to="/terms" className="hover:underline underline-offset-4">
            Terms &amp; Conditions
          </Link>
          <Link to="/contact" className="hover:underline underline-offset-4">
            Contact Us
          </Link>
        </div>
      </section>
    </div>
  )
}
