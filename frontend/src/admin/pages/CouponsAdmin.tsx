import { useCallback, useEffect, useState } from 'react'
import {
  createCoupon,
  deactivateCoupon,
  listCoupons,
  updateCoupon,
  type CouponDto,
  type CouponType,
  type CouponWriteRequest,
} from '../../api/admin/coupons'
import { ApiClientError } from '../../api/client'

/**
 * Admin coupons page: lists all coupons (including inactive), with create,
 * edit, and deactivate actions via /api/admin/coupons. Client-side validation
 * mirrors the server's write rules (Requirement 3.11); server errors are shown
 * with the form input preserved (Requirement 7.7), and the list is refetched
 * after every successful mutation (Requirement 7.4).
 */

interface FormState {
  code: string
  type: CouponType
  value: string
  minOrder: string
  validFrom: string
  validTo: string
  usageLimit: string
  onePerCustomer: boolean
}

const EMPTY_FORM: FormState = {
  code: '',
  type: 'PERCENT',
  value: '',
  minOrder: '',
  validFrom: '',
  validTo: '',
  usageLimit: '',
  onePerCustomer: false,
}

const CODE_PATTERN = /^[A-Za-z0-9_-]{3,40}$/

type FieldErrors = Partial<Record<keyof FormState, string>>

/** Mirrors the server-side write validation (Requirement 3.11). */
function validate(form: FormState): FieldErrors {
  const errors: FieldErrors = {}
  if (!CODE_PATTERN.test(form.code.trim())) {
    errors.code = 'Code must be 3–40 characters using letters, numbers, - or _.'
  }
  const value = Number(form.value)
  if (form.value.trim() === '' || Number.isNaN(value) || value < 0) {
    errors.value = 'Value must be a non-negative number.'
  } else if (form.type === 'PERCENT' && value > 100) {
    errors.value = 'Percent value cannot exceed 100.'
  }
  if (form.minOrder.trim() !== '') {
    const minOrder = Number(form.minOrder)
    if (Number.isNaN(minOrder) || minOrder < 0) {
      errors.minOrder = 'Min order must be a non-negative number.'
    }
  }
  if (form.usageLimit.trim() !== '') {
    const usageLimit = Number(form.usageLimit)
    if (Number.isNaN(usageLimit) || usageLimit < 0 || !Number.isInteger(usageLimit)) {
      errors.usageLimit = 'Usage limit must be a non-negative whole number.'
    }
  }
  if (form.validFrom && form.validTo && new Date(form.validFrom) > new Date(form.validTo)) {
    errors.validTo = 'Valid from must be on or before valid to.'
  }
  return errors
}

function toWriteRequest(form: FormState): CouponWriteRequest {
  const req: CouponWriteRequest = {
    code: form.code.trim(),
    type: form.type,
    value: Number(form.value),
    minOrder: form.minOrder.trim() === '' ? null : Number(form.minOrder),
    validFrom: form.validFrom ? new Date(form.validFrom).toISOString() : null,
    validTo: form.validTo ? new Date(form.validTo).toISOString() : null,
    usageLimit: form.usageLimit.trim() === '' ? null : Number(form.usageLimit),
  }
  if (form.onePerCustomer) {
    req.perUserLimit = 1
  }
  return req
}

function getCouponStatus(coupon: CouponDto): { label: string; className: string } {
  if (!coupon.active) {
    return { label: 'Inactive', className: 'bg-outline-variant/20 text-secondary' }
  }
  if (coupon.validTo && new Date(coupon.validTo).getTime() < Date.now()) {
    return { label: 'Expired', className: 'bg-error/10 text-error' }
  }
  if (coupon.usageLimit !== null && coupon.usedCount >= coupon.usageLimit) {
    return { label: 'Limit Reached', className: 'bg-error/10 text-error' }
  }
  return { label: 'Active', className: 'bg-primary/10 text-primary' }
}

/** ISO timestamp → value for a datetime-local input (local time, minutes precision). */
function isoToLocalInput(iso: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function formatDate(iso: string | null): string {
  return iso ? new Date(iso).toLocaleString() : '—'
}

const LABEL_CLASS = 'font-label-caps text-label-caps text-secondary block mb-1'
const INPUT_CLASS =
  'w-full border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300'
const TH_CLASS = 'font-label-caps text-label-caps text-secondary text-left px-3 py-2'
const TD_CLASS = 'px-3 py-2 text-primary border-t border-outline-variant/20'

export function CouponsAdmin() {
  const [coupons, setCoupons] = useState<CouponDto[]>([])
  const [loading, setLoading] = useState(true)
  const [listError, setListError] = useState<string | null>(null)
  const [form, setForm] = useState<FormState>(EMPTY_FORM)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [serverError, setServerError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const refetch = useCallback(async () => {
    try {
      setCoupons(await listCoupons())
      setListError(null)
    } catch (e) {
      setListError(e instanceof ApiClientError ? e.message : 'Could not load coupons.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void refetch()
  }, [refetch])

  const setField = (field: keyof FormState) => (value: string) => {
    setForm((prev) => ({ ...prev, [field]: value }))
  }

  const resetForm = () => {
    setForm(EMPTY_FORM)
    setEditingId(null)
    setFieldErrors({})
    setServerError(null)
  }

  const startEdit = (coupon: CouponDto) => {
    setEditingId(coupon.id)
    setFieldErrors({})
    setServerError(null)
    setForm({
      code: coupon.code,
      type: coupon.type,
      value: String(coupon.value),
      minOrder: coupon.minOrder === null ? '' : String(coupon.minOrder),
      validFrom: isoToLocalInput(coupon.validFrom),
      validTo: isoToLocalInput(coupon.validTo),
      usageLimit: coupon.usageLimit === null ? '' : String(coupon.usageLimit),
      onePerCustomer: (coupon.perUserLimit ?? null) === 1,
    })
  }

  const handleSubmit = async (event: React.FormEvent) => {
    event.preventDefault()
    setServerError(null)
    const errors = validate(form)
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return
    setSubmitting(true)
    try {
      const request = toWriteRequest(form)
      if (editingId === null) {
        await createCoupon(request)
      } else {
        await updateCoupon(editingId, request)
      }
      // Reflect the server response in the list before further actions (Req 7.4).
      await refetch()
      resetForm()
    } catch (e) {
      // Never clear the form on error — preserve the admin's input (Req 7.7).
      setServerError(e instanceof ApiClientError ? e.message : 'Something went wrong. Please try again.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleDeactivate = async (id: number) => {
    setServerError(null)
    try {
      await deactivateCoupon(id)
      await refetch()
    } catch (e) {
      setServerError(e instanceof ApiClientError ? e.message : 'Could not deactivate the coupon.')
    }
  }

  const fieldError = (field: keyof FormState) =>
    fieldErrors[field] ? (
      <p id={`coupon-${field}-error`} className="text-error text-sm mt-1">
        {fieldErrors[field]}
      </p>
    ) : null

  return (
    <section aria-label="Coupons">
      <h2 className="font-headline-md text-headline-md text-primary mb-6">Coupons</h2>

      <form onSubmit={handleSubmit} className="mb-10 max-w-3xl" noValidate>
        <h3 className="font-label-caps text-label-caps text-primary mb-4">
          {editingId === null ? 'Create coupon' : `Edit coupon #${editingId}`}
        </h3>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div>
            <label htmlFor="coupon-code" className={LABEL_CLASS}>
              Code
            </label>
            <input
              id="coupon-code"
              type="text"
              className={INPUT_CLASS}
              value={form.code}
              onChange={(e) => setField('code')(e.target.value)}
              aria-invalid={fieldErrors.code ? true : undefined}
              aria-describedby={fieldErrors.code ? 'coupon-code-error' : undefined}
            />
            {fieldError('code')}
          </div>
          <div>
            <label htmlFor="coupon-type" className={LABEL_CLASS}>
              Type
            </label>
            <select
              id="coupon-type"
              className={INPUT_CLASS}
              value={form.type}
              onChange={(e) => setField('type')(e.target.value)}
            >
              <option value="PERCENT">Percent</option>
              <option value="FLAT">Flat</option>
            </select>
          </div>
          <div>
            <label htmlFor="coupon-value" className={LABEL_CLASS}>
              Value
            </label>
            <input
              id="coupon-value"
              type="number"
              min="0"
              step="0.01"
              className={INPUT_CLASS}
              value={form.value}
              onChange={(e) => setField('value')(e.target.value)}
              aria-invalid={fieldErrors.value ? true : undefined}
              aria-describedby={fieldErrors.value ? 'coupon-value-error' : undefined}
            />
            {fieldError('value')}
          </div>
          <div>
            <label htmlFor="coupon-min-order" className={LABEL_CLASS}>
              Min order (optional)
            </label>
            <input
              id="coupon-min-order"
              type="number"
              min="0"
              step="0.01"
              className={INPUT_CLASS}
              value={form.minOrder}
              onChange={(e) => setField('minOrder')(e.target.value)}
              aria-invalid={fieldErrors.minOrder ? true : undefined}
              aria-describedby={fieldErrors.minOrder ? 'coupon-minOrder-error' : undefined}
            />
            {fieldError('minOrder')}
          </div>
          <div>
            <label htmlFor="coupon-valid-from" className={LABEL_CLASS}>
              Valid from (optional)
            </label>
            <input
              id="coupon-valid-from"
              type="datetime-local"
              className={INPUT_CLASS}
              value={form.validFrom}
              onChange={(e) => setField('validFrom')(e.target.value)}
            />
          </div>
          <div>
            <label htmlFor="coupon-valid-to" className={LABEL_CLASS}>
              Valid to (optional)
            </label>
            <input
              id="coupon-valid-to"
              type="datetime-local"
              className={INPUT_CLASS}
              value={form.validTo}
              onChange={(e) => setField('validTo')(e.target.value)}
              aria-invalid={fieldErrors.validTo ? true : undefined}
              aria-describedby={fieldErrors.validTo ? 'coupon-validTo-error' : undefined}
            />
            {fieldError('validTo')}
          </div>
          <div>
            <label htmlFor="coupon-usage-limit" className={LABEL_CLASS}>
              Usage limit (optional)
            </label>
            <input
              id="coupon-usage-limit"
              type="number"
              min="0"
              step="1"
              placeholder="e.g. 10 or 15 (blank = unlimited)"
              className={INPUT_CLASS}
              value={form.usageLimit}
              onChange={(e) => setField('usageLimit')(e.target.value)}
              aria-invalid={fieldErrors.usageLimit ? true : undefined}
              aria-describedby={fieldErrors.usageLimit ? 'coupon-usageLimit-error' : undefined}
            />
            <div className="flex flex-wrap gap-2 mt-2">
              {[
                { label: '10 uses', value: '10' },
                { label: '15 uses', value: '15' },
                { label: '25 uses', value: '25' },
                { label: 'Unlimited', value: '' },
              ].map((preset) => (
                <button
                  key={preset.label}
                  type="button"
                  onClick={() => setField('usageLimit')(preset.value)}
                  className="text-xs px-2.5 py-1 border border-outline-variant/40 text-secondary hover:border-primary hover:text-primary transition-colors"
                >
                  {preset.label}
                </button>
              ))}
            </div>
            {fieldError('usageLimit')}
          </div>
          <div className="flex items-center pt-4">
            <label className="flex items-center gap-3 cursor-pointer">
              <input
                id="coupon-one-per-customer"
                type="checkbox"
                checked={form.onePerCustomer}
                onChange={(e) => setForm((prev) => ({ ...prev, onePerCustomer: e.target.checked }))}
                className="w-4 h-4 rounded border-outline-variant text-primary focus:ring-primary"
              />
              <span className="text-sm text-primary">
                One use per customer <span className="text-secondary">(1 order per user)</span>
              </span>
            </label>
          </div>
        </div>

        {serverError && (
          <p role="alert" className="text-error mt-4">
            {serverError}
          </p>
        )}

        <div className="flex gap-4 mt-6">
          <button
            type="submit"
            disabled={submitting}
            className="font-label-caps text-label-caps px-6 py-2 border border-primary text-primary hover:bg-primary hover:text-on-primary transition-colors duration-300 disabled:opacity-50"
          >
            {editingId === null ? 'Create coupon' : 'Save changes'}
          </button>
          {editingId !== null && (
            <button
              type="button"
              onClick={resetForm}
              className="font-label-caps text-label-caps px-6 py-2 text-secondary hover:text-primary transition-colors duration-300"
            >
              Cancel
            </button>
          )}
        </div>
      </form>

      {loading ? (
        <p className="text-secondary">Loading coupons…</p>
      ) : listError ? (
        <p role="alert" className="text-error">
          {listError}
        </p>
      ) : coupons.length === 0 ? (
        <p className="text-secondary">No coupons yet.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full border border-outline-variant/30">
            <thead>
              <tr>
                <th className={TH_CLASS}>Code</th>
                <th className={TH_CLASS}>Type</th>
                <th className={TH_CLASS}>Value</th>
                <th className={TH_CLASS}>Min order</th>
                <th className={TH_CLASS}>Valid from</th>
                <th className={TH_CLASS}>Valid to</th>
                <th className={TH_CLASS}>Usage</th>
                <th className={TH_CLASS}>Status</th>
                <th className={TH_CLASS}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {coupons.map((coupon) => {
                const status = getCouponStatus(coupon)
                return (
                <tr key={coupon.id}>
                  <td className={`${TD_CLASS} font-semibold`}>{coupon.code}</td>
                  <td className={TD_CLASS}>{coupon.type}</td>
                  <td className={TD_CLASS}>
                    {coupon.type === 'PERCENT' ? `${coupon.value}%` : `₹${coupon.value}`}
                  </td>
                  <td className={TD_CLASS}>{coupon.minOrder === null ? '—' : `₹${coupon.minOrder}`}</td>
                  <td className={TD_CLASS}>{formatDate(coupon.validFrom)}</td>
                  <td className={TD_CLASS}>{formatDate(coupon.validTo)}</td>
                  <td className={TD_CLASS}>
                    <div>
                      {coupon.usedCount}
                      {coupon.usageLimit !== null ? ` / ${coupon.usageLimit}` : ' / ∞'}
                    </div>
                    {coupon.perUserLimit != null && (
                      <span className="inline-block mt-1 text-[11px] px-2 py-0.5 bg-surface-container-low text-secondary rounded">
                        {coupon.perUserLimit} / customer
                      </span>
                    )}
                  </td>
                  <td className={TD_CLASS}>
                    <span className={`inline-block text-xs px-2.5 py-0.5 rounded-full font-medium ${status.className}`}>
                      {status.label}
                    </span>
                  </td>
                  <td className={TD_CLASS}>
                    <div className="flex gap-3">
                      <button
                        type="button"
                        onClick={() => startEdit(coupon)}
                        className="font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300"
                      >
                        Edit
                      </button>
                      {coupon.active && (
                        <button
                          type="button"
                          onClick={() => void handleDeactivate(coupon.id)}
                          className="font-label-caps text-label-caps text-error hover:opacity-70 transition-opacity duration-300"
                        >
                          Deactivate
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
