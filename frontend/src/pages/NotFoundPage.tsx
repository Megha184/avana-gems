import { useEffect } from 'react'
import { Link } from 'react-router-dom'

export function NotFoundPage() {
  useEffect(() => {
    const prevTitle = document.title
    document.title = 'Page Not Found — Avana Gems'
    const meta = document.createElement('meta')
    meta.name = 'robots'
    meta.content = 'noindex'
    document.head.appendChild(meta)
    return () => {
      document.title = prevTitle
      meta.remove()
    }
  }, [])

  return (
    <section className="not-found-page max-w-2xl mx-auto px-margin-mobile md:px-margin-desktop py-section-gap min-h-[50vh] flex flex-col items-center justify-center text-center">
      <p className="font-label-caps text-label-caps text-primary tracking-widest">Lost in the ether</p>
      <h1 className="mt-4 font-display-lg text-display-lg text-on-surface">Page not found</h1>
      <p className="mt-4 font-body-lg text-body-lg text-on-surface-variant max-w-md">
        The path you followed doesn&apos;t lead anywhere — but your journey isn&apos;t over.
      </p>
      <div className="mt-10 flex flex-col sm:flex-row gap-4">
        <Link
          to="/"
          className="rounded-full bg-primary px-8 py-4 font-label-caps text-label-caps text-on-primary shadow-sm transition-transform active:scale-[0.98] hover:opacity-95"
        >
          Return Home
        </Link>
        <Link
          to="/shop"
          className="rounded-full border border-primary-container px-8 py-4 font-label-caps text-label-caps text-primary transition-colors hover:bg-primary-fixed/20"
        >
          Explore the Collection
        </Link>
      </div>
    </section>
  )
}
