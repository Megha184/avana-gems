import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { ApiClientError } from '../api/client'

export function RegisterPage() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setSubmitting(true)
    try {
      await register(name, email, phone, password)
      navigate('/')
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Something went wrong')
    } finally {
      setSubmitting(false)
    }
  }

  const inputClass =
    'rounded-lg border border-outline-variant bg-pearl-white px-4 py-3 font-body-md text-body-md text-on-surface focus:border-primary focus:ring-1 focus:ring-primary outline-none'
  const labelSpan = 'font-label-caps text-label-caps text-on-surface-variant'

  return (
    <div className="flex items-center justify-center bg-cream-bg px-margin-mobile py-16 md:px-margin-desktop min-h-[calc(100vh-6rem)]">
      <div className="w-full max-w-md">
        <p className="font-label-caps text-label-caps text-primary">Join the Soul Circle</p>
        <h1 className="mt-2 font-headline-lg text-headline-lg text-on-surface">
          Create your Avana Gems account
        </h1>
        <p className="mt-2 font-body-md text-body-md text-on-surface-variant">
          An account lets you keep a cart, place orders and track your rituals.
        </p>

        <form onSubmit={onSubmit} className="mt-6 flex flex-col gap-5">
          <label className="flex flex-col gap-2">
            <span className={labelSpan}>Full name</span>
            <input value={name} onChange={(e) => setName(e.target.value)} required className={inputClass} />
          </label>
          <label className="flex flex-col gap-2">
            <span className={labelSpan}>Email</span>
            <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required className={inputClass} />
          </label>
          <label className="flex flex-col gap-2">
            <span className={labelSpan}>Phone (10 digits)</span>
            <input value={phone} onChange={(e) => setPhone(e.target.value)} pattern="\d{10}" required className={inputClass} />
          </label>
          <label className="flex flex-col gap-2">
            <span className={labelSpan}>Password (min 8 characters)</span>
            <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} minLength={8} required className={inputClass} />
          </label>

          {error && (
            <p role="alert" className="rounded-lg bg-error-container px-4 py-3 font-body-md text-sm text-on-error-container">
              {error}
            </p>
          )}

          <button
            type="submit"
            disabled={submitting}
            className="mt-2 rounded-full bg-primary px-6 py-4 font-label-caps text-label-caps text-on-primary shadow-sm transition-transform active:scale-[0.98] hover:opacity-95 disabled:opacity-60"
          >
            {submitting ? 'Creating…' : 'Create account'}
          </button>
        </form>

        <p className="mt-6 font-body-md text-body-md text-on-surface-variant">
          Already have an account?{' '}
          <Link to="/login" className="text-primary underline underline-offset-4 hover:opacity-70">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  )
}
