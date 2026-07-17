import { useState, type FormEvent } from 'react'
import type { AddressInput } from '../api/orders'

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
    const missing = required.some((key) => !String(form[key] ?? '').trim())
    if (missing) {
      setError('Please fill all required fields.')
      return
    }
    setSubmitting(true)
    try {
      await onSubmit(form)
      setForm(EMPTY)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form className="address-form" onSubmit={handleSubmit}>
      {error && <p className="error">{error}</p>}
      <label>
        Name
        <input value={form.name} onChange={(e) => set('name', e.target.value)} required />
      </label>
      <label>
        Address line 1
        <input value={form.line1} onChange={(e) => set('line1', e.target.value)} required />
      </label>
      <label>
        Address line 2
        <input value={form.line2 ?? ''} onChange={(e) => set('line2', e.target.value)} />
      </label>
      <label>
        City
        <input value={form.city} onChange={(e) => set('city', e.target.value)} required />
      </label>
      <label>
        State
        <input value={form.state} onChange={(e) => set('state', e.target.value)} required />
      </label>
      <label>
        Pincode
        <input value={form.pincode} onChange={(e) => set('pincode', e.target.value)} required />
      </label>
      <label>
        Phone
        <input value={form.phone} onChange={(e) => set('phone', e.target.value)} required />
      </label>
      <label className="checkbox-label">
        <input
          type="checkbox"
          checked={form.makeDefault}
          onChange={(e) => set('makeDefault', e.target.checked)}
        />
        Make this my default address
      </label>
      <div className="address-form-actions">
        <button type="submit" disabled={submitting}>
          {submitting ? 'Saving…' : 'Save address'}
        </button>
        {onCancel && (
          <button type="button" onClick={onCancel} disabled={submitting}>
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
