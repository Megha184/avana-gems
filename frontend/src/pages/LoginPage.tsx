import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { api, ApiClientError } from '../api/client'

const SHOW_DEMO_LOGIN = import.meta.env.DEV
const DEMO_EMAIL = 'demo@avanagems.com'
const DEMO_PASSWORD = 'avana123'

export function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const redirect = searchParams.get('redirect')
  const [email, setEmail] = useState(SHOW_DEMO_LOGIN ? DEMO_EMAIL : '')
  const [password, setPassword] = useState(SHOW_DEMO_LOGIN ? DEMO_PASSWORD : '')
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [forgotMode, setForgotMode] = useState(false)
  const [resetPhone, setResetPhone] = useState('')
  const [newPassword, setNewPassword] = useState('')

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    setSubmitting(true)
    try {
      await login(email, password)
      // Only follow same-origin paths; reject protocol-relative targets like //evil.com.
      const safe =
        redirect && redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/'
      navigate(safe)
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Something went wrong')
    } finally {
      setSubmitting(false)
    }
  }

  const onResetSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setNotice(null)
    setSubmitting(true)
    try {
      await api<void>('/api/auth/reset-password', {
        method: 'POST',
        body: { email, phone: resetPhone, newPassword },
      })
      setForgotMode(false)
      setResetPhone('')
      setNewPassword('')
      setPassword('')
      setNotice('Password updated. Please sign in with your new password.')
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Could not reset password')
    } finally {
      setSubmitting(false)
    }
  }

  const fillDemo = () => {
    setEmail(DEMO_EMAIL)
    setPassword(DEMO_PASSWORD)
    setError(null)
  }

  return (
    <div className="min-h-[calc(100vh-6rem)] grid md:grid-cols-2">
      {/* Left brand panel */}
      <section className="relative hidden md:flex flex-col justify-between overflow-hidden bg-inverse-surface text-inverse-on-surface p-margin-desktop">
        <div
          className="absolute inset-0 opacity-40 bg-cover bg-center"
          style={{
            backgroundImage:
              'radial-gradient(circle at 30% 20%, rgba(212,175,55,0.35), transparent 55%), radial-gradient(circle at 70% 80%, rgba(131,51,198,0.35), transparent 55%)',
          }}
          aria-hidden="true"
        />
        <div className="relative z-10">
          <span className="font-headline-lg text-headline-lg tracking-widest uppercase text-primary-fixed">
            Avana Gems
          </span>
        </div>
        <div className="relative z-10 max-w-md">
          <h2 className="font-display-lg text-display-lg leading-tight">
            Jewellery for the Divine Soul
          </h2>
          <p className="mt-4 font-body-lg text-body-lg text-inverse-on-surface/80">
            Ethically sourced, high-vibration gemstones — hand-crafted to resonate with your
            highest intention.
          </p>
        </div>
        <p className="relative z-10 font-label-caps text-label-caps text-inverse-on-surface/60">
          Ethically Sourced · AA+ Grade Crystals · Hand Crafted
        </p>
      </section>

      {/* Right form panel */}
      <section className="flex items-center justify-center bg-cream-bg px-margin-mobile py-16 md:px-margin-desktop">
        <div className="w-full max-w-md">
          <p className="font-label-caps text-label-caps text-primary">Welcome back</p>
          <h1 className="mt-2 font-headline-lg text-headline-lg text-on-surface">
            Sign in to your sanctuary
          </h1>
          <p className="mt-2 font-body-md text-body-md text-on-surface-variant">
            Enter your details to continue your ritual.
          </p>

          {/* Demo credentials helper (dev only) */}
          {SHOW_DEMO_LOGIN && (
            <div className="mt-6 rounded-xl border border-primary-container/50 bg-primary-fixed/30 p-4">
              <p className="font-label-caps text-label-caps text-on-primary-container">Demo login</p>
              <p className="mt-1 font-body-md text-sm text-on-surface-variant">
                Email <span className="font-semibold text-on-surface">{DEMO_EMAIL}</span>
                <br />
                Password <span className="font-semibold text-on-surface">{DEMO_PASSWORD}</span>
              </p>
              <button
                type="button"
                onClick={fillDemo}
                className="mt-2 font-label-caps text-label-caps text-primary underline underline-offset-4 hover:opacity-70"
              >
                Fill demo credentials
              </button>
            </div>
          )}

          {notice && (
            <p role="status" className="mt-4 rounded-lg border border-emerald-accent/40 bg-emerald-accent/10 px-4 py-3 font-body-md text-sm text-on-surface">
              {notice}
            </p>
          )}

          {forgotMode ? (
            <form onSubmit={onResetSubmit} className="mt-6 flex flex-col gap-5">
              <label className="flex flex-col gap-2">
                <span className="font-label-caps text-label-caps text-on-surface-variant">Registered Email</span>
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  required
                  autoComplete="email"
                  className="rounded-lg border border-outline-variant bg-pearl-white px-4 py-3 font-body-md text-body-md text-on-surface focus:border-primary focus:ring-1 focus:ring-primary outline-none"
                />
              </label>
              <label className="flex flex-col gap-2">
                <span className="font-label-caps text-label-caps text-on-surface-variant">Registered Phone (10 digits)</span>
                <input
                  type="tel"
                  inputMode="numeric"
                  maxLength={10}
                  pattern="\d{10}"
                  value={resetPhone}
                  onChange={(e) => setResetPhone(e.target.value)}
                  required
                  autoComplete="tel"
                  className="rounded-lg border border-outline-variant bg-pearl-white px-4 py-3 font-body-md text-body-md text-on-surface focus:border-primary focus:ring-1 focus:ring-primary outline-none"
                />
              </label>
              <label className="flex flex-col gap-2">
                <span className="font-label-caps text-label-caps text-on-surface-variant">New Password (min 8 characters)</span>
                <input
                  type="password"
                  minLength={8}
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  required
                  autoComplete="new-password"
                  className="rounded-lg border border-outline-variant bg-pearl-white px-4 py-3 font-body-md text-body-md text-on-surface focus:border-primary focus:ring-1 focus:ring-primary outline-none"
                />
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
                {submitting ? 'Updating…' : 'Reset Password'}
              </button>
              <button
                type="button"
                onClick={() => {
                  setForgotMode(false)
                  setError(null)
                }}
                className="font-label-caps text-label-caps text-secondary hover:text-primary underline underline-offset-4"
              >
                ← Back to Sign In
              </button>
            </form>
          ) : (
          <form onSubmit={onSubmit} className="mt-6 flex flex-col gap-5">
            <label className="flex flex-col gap-2">
              <span className="font-label-caps text-label-caps text-on-surface-variant">Email</span>
              <input
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
                autoComplete="email"
                className="rounded-lg border border-outline-variant bg-pearl-white px-4 py-3 font-body-md text-body-md text-on-surface focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </label>
            <div className="flex flex-col gap-2">
              <div className="flex items-center justify-between">
                <label htmlFor="login-password" className="font-label-caps text-label-caps text-on-surface-variant">Password</label>
                <button
                  type="button"
                  onClick={() => {
                    setForgotMode(true)
                    setError(null)
                    setNotice(null)
                  }}
                  className="font-label-caps text-label-caps text-primary underline underline-offset-4 hover:opacity-70"
                >
                  Forgot password?
                </button>
              </div>
              <input
                id="login-password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                autoComplete="current-password"
                className="rounded-lg border border-outline-variant bg-pearl-white px-4 py-3 font-body-md text-body-md text-on-surface focus:border-primary focus:ring-1 focus:ring-primary outline-none"
              />
            </div>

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
              {submitting ? 'Signing in…' : 'Sign In'}
            </button>
          </form>
          )}

          <p className="mt-6 font-body-md text-body-md text-on-surface-variant">
            New to Avana Gems?{' '}
            <Link to="/register" className="text-primary underline underline-offset-4 hover:opacity-70">
              Create an account
            </Link>
          </p>
        </div>
      </section>
    </div>
  )
}
