import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  listCollections,
  listProducts,
  type CollectionDto,
  type ProductSummary,
} from '../api/catalog'
import { listBlogPosts, type BlogPostSummary } from '../api/blog'
import {
  getPublishedContent,
  type FounderPayload,
  type PublishedContent,
  type TestimonialPayload,
} from '../api/content'
import { FounderCarousel } from '../components/FounderCarousel'
import { QuizTeaser } from '../components/QuizTeaser'
import { formatInr, hasDiscount } from '../lib/format'

export function HomePage() {
  const [collections, setCollections] = useState<CollectionDto[]>([])
  const [bestSellers, setBestSellers] = useState<ProductSummary[]>([])
  const [whatsNew, setWhatsNew] = useState<ProductSummary[]>([])
  const [blogPosts, setBlogPosts] = useState<BlogPostSummary[]>([])
  const [content, setContent] = useState<PublishedContent>({})
  const [testimonialIndex, setTestimonialIndex] = useState(0)
  const whatsNewRef = useRef<HTMLDivElement>(null)

  const scrollWhatsNew = (direction: 1 | -1) => {
    const el = whatsNewRef.current
    if (el) el.scrollBy({ left: direction * el.clientWidth * 0.9, behavior: 'smooth' })
  }

  useEffect(() => {
    let cancelled = false

    getPublishedContent()
      .then((fetched) => {
        if (!cancelled) setContent(fetched)
      })
      .catch(() => {
        // Omit content-driven sections when the fetch fails.
      })

    listCollections()
      .then((fetched) => {
        if (!cancelled) setCollections(fetched)
      })
      .catch(() => {
        // Leave collections empty if the fetch fails.
      })

    listProducts({ sort: 'rating', size: 4 })
      .then((p) => {
        if (!cancelled) setBestSellers(p.content)
      })
      .catch(() => {
        // Leave best sellers empty if the fetch fails.
      })

    listBlogPosts({ size: 3 })
      .then((p) => {
        if (!cancelled) setBlogPosts(p.content)
      })
      .catch(() => {
        // Omit the journal rail if the fetch fails.
      })

    listProducts({ sort: 'newest', size: 8 })
      .then((p) => {
        if (!cancelled) setWhatsNew(p.content)
      })
      .catch(() => {
        // Omit the What's New section when the fetch fails.
      })

    return () => {
      cancelled = true
    }
  }, [])

  const blessing = bestSellers[0]
  // Design shows exactly four curation tiles in a 2x2 grid.
  const featuredCollections = collections.slice(0, 4)

  const testimonials = (content.TESTIMONIAL ?? []).map((block) => block.payload as TestimonialPayload)
  const testimonial = testimonials[Math.min(testimonialIndex, testimonials.length - 1)]

  // Meet the Founder: prefer a published RICH_TEXT block, else a static fallback.
  const founderBlock = (content.RICH_TEXT ?? []).find((block) => block.blockKey === 'home.founder')
  const founderHtml = founderBlock ? (founderBlock.payload as FounderPayload).html : undefined

  const [newsletterEmail, setNewsletterEmail] = useState('')
  const [newsletterError, setNewsletterError] = useState<string | null>(null)
  const [newsletterSuccess, setNewsletterSuccess] = useState<string | null>(null)
  const [newsletterSubmitting, setNewsletterSubmitting] = useState(false)

  const handleNewsletterSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setNewsletterError(null)
    setNewsletterSuccess(null)
    const trimmed = newsletterEmail.trim()
    if (!trimmed) {
      setNewsletterError('Email is required')
      return
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
      setNewsletterError('Please enter a valid email address')
      return
    }
    setNewsletterSubmitting(true)
    try {
      const res = await fetch('/api/newsletter/subscribe', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email: trimmed }),
      })
      if (!res.ok) {
        const body = await res.json().catch(() => null)
        setNewsletterError(body?.message || 'Could not subscribe right now. Please try again.')
        return
      }
      setNewsletterEmail('')
      setNewsletterSuccess('Thank you for subscribing to the Soul Circle!')
    } catch {
      setNewsletterError('Could not subscribe right now. Please try again.')
    } finally {
      setNewsletterSubmitting(false)
    }
  }

  return (
    <div className="bg-cream-bg">
      {/* Hero: calm cream, centered type, no video (per design) */}
      <section className="relative flex items-center justify-center py-section-gap bg-cream-bg">
        <div className="relative z-10 text-center px-margin-mobile max-w-4xl mx-auto space-y-8">
          <span className="font-label-caps text-label-caps tracking-[0.3em] text-primary uppercase block mb-4">
            Ethereal Craftsmanship
          </span>
          <h1 className="font-display-lg text-display-lg text-on-surface leading-tight md:text-6xl">
            Avana Gems: Jewellery for the Divine Soul
          </h1>
          <p className="font-body-lg text-body-lg text-secondary max-w-2xl mx-auto">
            Ethically sourced, energetically aligned gemstones curated to resonate with your highest vibration.
          </p>
          <div className="pt-8 flex flex-col sm:flex-row gap-4 justify-center">
            <Link
              to="/shop"
              className="px-10 py-4 bg-on-background text-white font-label-caps text-label-caps hover:bg-primary transition-all duration-500 tracking-widest active:scale-95"
            >
              EXPLORE COLLECTIONS
            </Link>
            <Link
              to="/philosophy"
              className="px-10 py-4 border border-primary text-primary font-label-caps text-label-caps hover:bg-primary hover:text-on-primary transition-all duration-500 tracking-widest active:scale-95"
            >
              OUR PHILOSOPHY
            </Link>
          </div>
        </div>
      </section>

      {/* Gemstone quiz teaser — soft top-of-funnel entry (links to the full /quiz page) */}
      <QuizTeaser />

      {/* What's New: latest arrivals, sourced from newest-sorted products */}
      {whatsNew.length > 0 && (
        <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
          <div className="max-w-7xl mx-auto mb-16 text-center">
            <span className="font-label-caps text-label-caps text-primary tracking-widest">JUST ARRIVED</span>
            <h2 className="font-display-lg text-display-lg text-on-surface mt-4">What&apos;s New</h2>
            <div className="w-24 h-px bg-primary mx-auto mt-6" />
          </div>
          <div className="max-w-7xl mx-auto relative">
            {/* Slide arrows (desktop) */}
            <button
              type="button"
              onClick={() => scrollWhatsNew(-1)}
              aria-label="Previous"
              className="hidden md:flex absolute -left-4 top-1/3 z-10 w-10 h-10 items-center justify-center rounded-full bg-white shadow-md text-primary hover:bg-primary hover:text-on-primary transition-colors"
            >
              <span className="material-symbols-outlined" aria-hidden="true">chevron_left</span>
            </button>
            <button
              type="button"
              onClick={() => scrollWhatsNew(1)}
              aria-label="Next"
              className="hidden md:flex absolute -right-4 top-1/3 z-10 w-10 h-10 items-center justify-center rounded-full bg-white shadow-md text-primary hover:bg-primary hover:text-on-primary transition-colors"
            >
              <span className="material-symbols-outlined" aria-hidden="true">chevron_right</span>
            </button>

            {/* Single-row, horizontally scrollable rail with snap */}
            <div
              ref={whatsNewRef}
              className="flex gap-gutter overflow-x-auto snap-x snap-mandatory scroll-smooth pb-2 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
            >
              {whatsNew.map((item) => (
                <Link
                  key={item.id}
                  to={`/products/${item.slug}`}
                  className="group block space-y-4 snap-start shrink-0 w-[78%] sm:w-[45%] md:w-[23%]"
                >
                  <div className="relative aspect-[4/5] overflow-hidden rounded-lg bg-surface-container-low">
                    {item.imageUrl && (
                      <img
                        src={item.imageUrl}
                        alt={item.name}
                        className="absolute inset-0 w-full h-full object-cover object-bottom transition-transform duration-700 group-hover:scale-105"
                        loading="lazy"
                      />
                    )}
                  </div>
                  <div className="space-y-2">
                    <h3 className="font-headline-md text-headline-md text-on-surface">{item.name}</h3>
                    <div className="flex items-center gap-3">
                      <span className="text-body-lg font-body-lg text-primary">{formatInr(item.sellingPrice)}</span>
                      {hasDiscount(item.discountPercent) && (
                        <span className="text-secondary line-through opacity-50">{formatInr(item.mrp)}</span>
                      )}
                    </div>
                  </div>
                </Link>
              ))}
            </div>
          </div>
        </section>
      )}

      {/* Meet the Founder: RICH_TEXT block when published, else a static fallback */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-white overflow-hidden">
        <div className="max-w-7xl mx-auto flex flex-col md:flex-row items-center gap-16">
          <FounderCarousel />
          <div className="w-full md:w-1/2 space-y-8">
            <div className="space-y-4">
              <span className="font-label-caps text-label-caps text-primary tracking-[0.3em]">OUR ORIGIN</span>
              <h2 className="font-display-lg text-display-lg text-on-surface">Meet the Founder</h2>
            </div>
            {founderHtml ? (
              <div
                className="space-y-6 text-secondary font-body-lg text-body-lg leading-relaxed"
                dangerouslySetInnerHTML={{ __html: founderHtml }}
              />
            ) : (
              <div className="space-y-6 text-secondary font-body-lg text-body-lg leading-relaxed">
                <p>
                  Avana Gems began with a single, stubborn conviction: that the stones we wear should be chosen
                  with the same care we bring to the intentions we set. What started as a personal search for
                  meaningful, ethically sourced gemstones grew into a studio devoted to craftsmanship, provenance,
                  and energy.
                </p>
                <p>
                  Every collection carries that founding spirit &mdash; a belief that beauty and purpose belong
                  together, and that the right piece can quietly change how you move through your day.
                </p>
              </div>
            )}
            <Link
              to="/journey"
              className="inline-flex items-center gap-4 text-primary font-label-caps text-label-caps tracking-widest group"
            >
              Learn Her Story
              <span className="w-8 h-px bg-primary group-hover:w-12 transition-all duration-300" />
            </Link>
          </div>
        </div>
      </section>

      {/* The Avana Story */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-white">
        <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-2 gap-gutter items-center">
          <div className="relative aspect-[4/5] overflow-hidden rounded-lg shadow-sm bg-surface-container-low">
            <img
              src="/scenes/story.jpg"
              alt="The Avana story"
              className="absolute inset-0 w-full h-full object-cover"
              loading="lazy"
            />
          </div>
          <div className="space-y-10 md:pl-16">
            <div className="space-y-4">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">THE UNIQUE PATH</span>
              <h2 className="font-display-lg text-display-lg text-on-surface">Ancient Wisdom, Modern Elegance</h2>
            </div>
            <div className="space-y-6 text-secondary font-body-lg text-body-lg leading-relaxed">
              <p>
                Avana Gems was born from the belief that jewellery should be as profound as the person wearing
                it &mdash; every piece hand-selected for its energy, provenance, and craftsmanship.
              </p>
            </div>
            <Link
              to="/philosophy"
              className="inline-flex items-center gap-4 text-primary font-label-caps text-label-caps tracking-widest group"
            >
              READ OUR STORY
              <span className="w-8 h-px bg-primary group-hover:w-12 transition-all duration-300" />
            </Link>
          </div>
        </div>
      </section>

      {/* Sacred Curations: fixed 2x2 of up to four collections */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
        <div className="max-w-7xl mx-auto mb-16 text-center">
          <h2 className="font-display-lg text-display-lg text-on-surface">Sacred Curations</h2>
          <div className="w-24 h-px bg-primary mx-auto mt-6" />
        </div>
        {featuredCollections.length > 0 && (
          <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-2 gap-gutter">
            {featuredCollections.map((collection, index) => (
              <Link
                key={collection.id}
                to={`/collections/${collection.slug}`}
                className="relative group overflow-hidden rounded-lg bg-surface-container-low aspect-[16/10]"
              >
                <img
                  src={`/collections/${collection.slug}.jpg`}
                  alt={collection.name}
                  className="absolute inset-0 w-full h-full object-cover transition-transform duration-700 group-hover:scale-105"
                  loading="lazy"
                />
                <div className="absolute inset-0 bg-black/30 group-hover:bg-black/40 transition-colors" />
                <div className="absolute bottom-8 left-8 text-white space-y-2">
                  <span className="font-label-caps text-label-caps tracking-widest opacity-80">
                    Collection {String(index + 1).padStart(2, '0')}
                  </span>
                  <h3 className="font-headline-lg text-headline-lg">{collection.name}</h3>
                </div>
              </Link>
            ))}
          </div>
        )}
      </section>

      {/* Blessing of the Month: real featured best-seller */}
      {blessing && (
        <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-white overflow-hidden">
          <div className="max-w-7xl mx-auto flex flex-col md:flex-row items-center gap-16">
            <div className="w-full md:w-1/2 relative">
              {blessing.imageUrl && (
                <img
                  className="w-full h-auto object-contain drop-shadow-2xl"
                  src={blessing.imageUrl}
                  alt={blessing.name}
                  loading="lazy"
                />
              )}
            </div>
            <div className="w-full md:w-1/2 space-y-8">
              <div className="space-y-4">
                <span className="font-label-caps text-label-caps text-primary tracking-[0.3em]">
                  BLESSING OF THE MONTH
                </span>
                <h2 className="font-display-lg text-display-lg text-on-surface">{blessing.name}</h2>
                <div className="flex items-center gap-4 pt-2">
                  <span className="text-headline-md font-headline-md text-primary">
                    {formatInr(blessing.sellingPrice)}
                  </span>
                  {hasDiscount(blessing.discountPercent) && (
                    <span className="text-secondary line-through opacity-50">{formatInr(blessing.mrp)}</span>
                  )}
                </div>
              </div>
              <p className="font-body-lg text-body-lg text-secondary">
                A high-vibration piece chosen this month to align your energy and elevate your everyday ritual.
              </p>
              <div className="flex flex-col gap-4">
                <Link
                  to={`/products/${blessing.slug}`}
                  className="w-full py-5 bg-on-background text-white font-label-caps text-label-caps tracking-[0.2em] hover:bg-primary transition-colors duration-500 active:scale-95 text-center"
                >
                  ADD TO RITUAL
                </Link>
                <Link
                  to={`/products/${blessing.slug}`}
                  className="text-center font-label-caps text-label-caps text-secondary underline underline-offset-8 decoration-outline-variant"
                >
                  View Full Ritual Details
                </Link>
              </div>
            </div>
          </div>
        </section>
      )}

      {/* Gems & Soul blog rail */}
      {blogPosts.length > 0 && (
        <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-surface-container-low">
          <div className="max-w-7xl mx-auto flex justify-between items-end mb-16">
            <div className="space-y-4">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">ENLIGHTENMENT</span>
              <h2 className="font-display-lg text-display-lg text-on-surface">Gems &amp; Soul</h2>
            </div>
            <Link
              to="/journal"
              className="font-label-caps text-label-caps text-secondary hover:text-primary border-b border-secondary/20 hover:border-primary pb-1 hidden md:block transition-colors duration-300"
            >
              EXPLORE THE JOURNAL
            </Link>
          </div>
          <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-3 gap-gutter">
            {blogPosts.map((post) => (
              <Link key={post.id} to={`/journal/${post.slug}`} className="group block">
                <div className="relative aspect-[3/4] overflow-hidden rounded-lg mb-6 bg-surface-container-high">
                  {post.coverImageUrl && (
                    <img
                      src={post.coverImageUrl}
                      alt={post.title}
                      className="absolute inset-0 w-full h-full object-cover transition-transform duration-700 group-hover:scale-105"
                      loading="lazy"
                    />
                  )}
                  <div className="absolute top-4 left-4 bg-pearl-white/90 backdrop-blur-sm px-3 py-1 rounded-full text-[10px] font-label-caps text-primary shadow-sm">
                    {post.category}
                  </div>
                </div>
                <h3 className="font-headline-md text-headline-md mb-2 group-hover:text-primary transition-colors">
                  {post.title}
                </h3>
                <p className="text-secondary font-body-md line-clamp-2">{post.excerpt}</p>
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Soulstars testimonial: from published content blocks */}
      {testimonial && (
        <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-white relative overflow-hidden">
          <div className="max-w-4xl mx-auto text-center space-y-12">
            <span className="material-symbols-outlined text-primary-container text-5xl" aria-hidden="true">format_quote</span>
            <p className="font-headline-md text-headline-md md:text-3xl italic leading-relaxed text-on-surface">
              &ldquo;{testimonial.quote}&rdquo;
            </p>
            <div className="space-y-2">
              <p className="font-label-caps text-label-caps tracking-widest text-primary uppercase">
                {testimonial.author}
              </p>
              <p className="text-[10px] font-label-caps text-secondary opacity-60" aria-label={`Rated ${testimonial.rating} out of 5`}>
                {'★'.repeat(testimonial.rating)}
              </p>
            </div>
            {testimonials.length > 1 && (
              <div className="flex justify-center gap-4 pt-8">
                {testimonials.map((t, index) => (
                  <button
                    key={`${t.author}-${index}`}
                    className={`w-3 h-3 rounded-full ${index === testimonialIndex ? 'bg-primary' : 'bg-outline-variant/30'}`}
                    aria-label={`Testimonial ${index + 1}`}
                    onClick={() => setTestimonialIndex(index)}
                  />
                ))}
              </div>
            )}
          </div>
        </section>
      )}

      {/* Join the Soul Circle newsletter */}
      <section className="py-24 px-margin-mobile md:px-margin-desktop bg-on-background text-white text-center">
        <div className="max-w-2xl mx-auto space-y-10">
          <h2 className="font-display-lg text-display-lg">Join the Soul Circle</h2>
          <p className="font-body-lg text-body-lg opacity-80">
            Receive moon cycle insights, rare gemstone alerts, and early access to bespoke openings.
          </p>
          <form
            className="flex flex-col md:flex-row gap-0 border-b border-white/30 pb-2"
            onSubmit={handleNewsletterSubmit}
            noValidate
          >
            <input
              className="bg-transparent border-none focus:ring-0 w-full text-white font-label-caps py-4 placeholder:text-white/40"
              placeholder="YOUR EMAIL ADDRESS"
              type="email"
              aria-label="Newsletter email address"
              required
              value={newsletterEmail}
              onChange={(e) => {
                setNewsletterEmail(e.target.value)
                if (newsletterError) setNewsletterError(null)
              }}
            />
            <button
              className="font-label-caps text-label-caps text-primary tracking-widest py-4 md:px-8 hover:text-white transition-colors disabled:opacity-50"
              type="submit"
              disabled={newsletterSubmitting}
            >
              {newsletterSubmitting ? 'SUBSCRIBING…' : 'SUBSCRIBE'}
            </button>
          </form>
          {newsletterError && (
            <p role="alert" className="text-sm text-red-300 font-body-md">
              {newsletterError}
            </p>
          )}
          {newsletterSuccess && (
            <p role="status" className="text-sm text-emerald-300 font-body-md">
              {newsletterSuccess}
            </p>
          )}
        </div>
      </section>
    </div>
  )
}
