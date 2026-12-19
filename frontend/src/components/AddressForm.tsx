import { useState, type FormEvent } from 'react'
import type { AddressInput } from '../api/orders'
import { ApiClientError } from '../api/client'

const EMPTY: AddressInput = {
  name: '',
  line1: '',
  line2: '',
  city: '',
  state: '',
  pincode: '',
  phone: '',
  makeDefault: false,
}

interface AddressFormProps {
  onSubmit: (input: AddressInput) => Promise<void> | void
  onCancel?: () => void
}

export function AddressForm({ onSubmit, onCancel }: AddressFormProps) {
  const [form, setForm] = useState<AddressInput>(EMPTY)
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const set = <K extends keyof AddressInput>(key: K, value: AddressInput[K]) =>
    setForm((prev) => ({ ...prev, [key]: value }))

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    const required: (keyof AddressInput)[] = ['name', 'line1', 'city', 'state', 'pincode', 'phone']
    if (required.some((key) => !String(form[key] ?? '').trim())) {
      setError('Please fill all required fields.')
      return
    }
    // Match the backend rules so we can give a clear message instead of a silent failure.
    if (!/^[1-9][0-9]{5}$/.test(form.pincode.trim())) {
      setError('Please enter a valid 6-digit pincode (it cannot start with 0).')
      return
    }
    if (!/^[0-9]{10}$/.test(form.phone.trim())) {
      setError('Please enter a valid 10-digit phone number (digits only, no +91 or spaces).')
      return
    }
    setSubmitting(true)
    try {
      await onSubmit({
        ...form,
        name: form.name.trim(),
        line1: form.line1.trim(),
        line2: form.line2?.trim() || undefined,
        city: form.city.trim(),
        state: form.state.trim(),
        pincode: form.pincode.trim(),
        phone: form.phone.trim(),
      })
      setForm(EMPTY)
    } catch (err) {
      // Surface the real reason (e.g. validation) instead of failing silently.
      setError(err instanceof ApiClientError ? err.message : 'Could not save the address. Please try again.')
    } finally {
      setSubmitting(false)
    }
  }

  const inputCls =
    'rounded-lg border border-outline-variant bg-pearl-white px-3 py-2 font-body-md text-body-md text-on-surface placeholder:text-on-surface-variant/45 focus:border-primary focus:ring-1 focus:ring-primary outline-none w-full'
  const labelCls = 'flex flex-col gap-1 font-label-caps text-label-caps text-on-surface-variant'

  return (
    <form className="address-form mt-4 grid grid-cols-1 sm:grid-cols-2 gap-4" onSubmit={handleSubmit}>
      {error && (
        <p role="alert" className="error sm:col-span-2 rounded-lg bg-error-container px-4 py-3 font-body-md text-sm text-on-error-container">
          {error}
        </p>
      )}
      <label className={`${labelCls} sm:col-span-2`}>
        Full name
        <input className={inputCls} value={form.name} onChange={(e) => set('name', e.target.value)} required />
      </label>
      <label className={`${labelCls} sm:col-span-2`}>
        Address line 1
        <input className={inputCls} value={form.line1} onChange={(e) => set('line1', e.target.value)} required />
      </label>
      <label className={`${labelCls} sm:col-span-2`}>
        Address line 2 (optional)
        <input className={inputCls} value={form.line2 ?? ''} onChange={(e) => set('line2', e.target.value)} />
      </label>
      <label className={labelCls}>
        City
        <input className={inputCls} value={form.city} onChange={(e) => set('city', e.target.value)} required />
      </label>
      <label className={labelCls}>
        State
        <input className={inputCls} value={form.state} onChange={(e) => set('state', e.target.value)} required />
      </label>
      <label className={labelCls}>
        Pincode
        <input className={inputCls} value={form.pincode} onChange={(e) => set('pincode', e.target.value)} inputMode="numeric" maxLength={6} placeholder="e.g. 411001" required />
      </label>
      <label className={labelCls}>
        Phone
        <input className={inputCls} value={form.phone} onChange={(e) => set('phone', e.target.value)} type="tel" inputMode="numeric" maxLength={10} placeholder="10-digit mobile number" required />
      </label>
      <label className="checkbox-label sm:col-span-2 flex items-center gap-2 font-body-md text-body-md text-on-surface">
        <input type="checkbox" checked={form.makeDefault} onChange={(e) => set('makeDefault', e.target.checked)} />
        Make this my default address
      </label>
      <div className="address-form-actions sm:col-span-2 flex gap-3">
        <button
          type="submit"
          disabled={submitting}
          className="rounded-full bg-primary px-6 py-3 font-label-caps text-label-caps text-on-primary hover:opacity-95 active:scale-[0.98] disabled:opacity-50"
        >
          {submitting ? 'Saving…' : 'Save address'}
        </button>
        {onCancel && (
          <button
            type="button"
            onClick={onCancel}
            disabled={submitting}
            className="rounded-full border border-outline-variant px-6 py-3 font-label-caps text-label-caps text-on-surface-variant hover:border-primary"
          >
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
