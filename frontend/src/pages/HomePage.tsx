import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  listCollections,
  listProducts,
  type CollectionDto,
  type CollectionType,
  type ProductSummary,
} from '../api/catalog'
import {
  getPublishedContent,
  type FaqPayload,
  type PublishedContent,
  type TestimonialPayload,
  type TrustStripPayload,
} from '../api/content'
import { ProductCard } from '../components/ProductCard'
import { formatInr, hasDiscount } from '../lib/format'

const RAIL_ORDER: { type: CollectionType; heading: string }[] = [
  { type: 'STONE', heading: 'Shop by Stone' },
  { type: 'PURPOSE', heading: 'Shop by Purpose' },
  { type: 'ZODIAC', heading: 'Shop by Zodiac' },
]
const RAIL_SIZE = 4

// Bento col-span slot pattern from ref-home.html, cycled for however many collections exist.
const BENTO_SPANS = ['md:col-span-8', 'md:col-span-4', 'md:col-span-4', 'md:col-span-8']

const BLOG_POSTS = [
  {
    category: 'MINDFULNESS',
    title: 'Understanding Amethyst',
    excerpt: 'Dive into the calming resonance of the stone of spirit...',
  },
  {
    category: 'INTENTION',
    title: 'The Power of Intention',
    excerpt: 'How to charge your jewelry with your personal goals...',
  },
  {
    category: 'WISDOM',
    title: 'A Guide to Rare Stones',
    excerpt: "Exploring the world's most high-vibration treasures...",
  },
]

interface Rail {
  heading: string
  slug: string
  collectionName: string
  products: ProductSummary[]
}

export function HomePage() {
  const [rails, setRails] = useState<Rail[]>([])
  const [collections, setCollections] = useState<CollectionDto[]>([])
  const [bestSellers, setBestSellers] = useState<ProductSummary[]>([])
  const [content, setContent] = useState<PublishedContent>({})
  const [testimonialIndex, setTestimonialIndex] = useState(0)

  useEffect(() => {
    let cancelled = false

    getPublishedContent()
      .then((fetched) => {
        if (!cancelled) setContent(fetched)
      })
      .catch(() => {
        // Requirement 5.8: omit content sections when the fetch fails.
      })

    listCollections()
      .then(async (fetched: CollectionDto[]) => {
        if (!cancelled) setCollections(fetched)

        const candidates = RAIL_ORDER.map(({ type, heading }) => {
          const first = fetched
            .filter((c) => c.collectionType === type)
            .sort((a, b) => a.sortOrder - b.sortOrder)[0]
          return first ? { heading, first } : null
        }).filter((c): c is { heading: string; first: CollectionDto } => c !== null)

        const built = await Promise.all(
          candidates.map(async ({ heading, first }) => {
            const page = await listProducts({ collection: first.slug, size: RAIL_SIZE })
            return { heading, slug: first.slug, collectionName: first.name, products: page.content }
          })
        )
        if (!cancelled) setRails(built)
      })
      .catch(() => {
        // Leave rails/collections empty if the collections/products fetch fails.
      })

    listProducts({ sort: 'rating', size: RAIL_SIZE })
      .then((p) => {
        if (!cancelled) setBestSellers(p.content)
      })
      .catch(() => {
        // Leave best sellers empty if the fetch fails.
      })

    return () => {
      cancelled = true
    }
  }, [])

  const blessing = bestSellers[0]

  // Requirement 5.5/5.8: sections render only when their type has active blocks.
  const trustItems = (content.TRUST_STRIP ?? []).flatMap(
    (block) => (block.payload as TrustStripPayload).items ?? [],
  )
  const testimonials = (content.TESTIMONIAL ?? []).map((block) => block.payload as TestimonialPayload)
  const faqs = (content.FAQ ?? []).map((block) => block.payload as FaqPayload)
  const testimonial = testimonials[Math.min(testimonialIndex, testimonials.length - 1)]

  return (
    <div className="bg-cream-bg">
      {/* Hero */}
      <section className="relative flex items-center justify-center overflow-hidden py-section-gap">
        <div className="relative z-10 text-center px-margin-mobile max-w-4xl mx-auto space-y-8">
          <span className="font-label-caps text-label-caps tracking-[0.3em] text-primary uppercase block mb-4">
            Ethereal Craftsmanship
          </span>
          <h1 className="font-display-lg text-display-lg text-on-surface leading-tight md:text-6xl">
            Avna Gems: Jewelry for the Divine Soul
          </h1>
          <p className="font-body-lg text-body-lg text-secondary max-w-2xl mx-auto">
            Ethically sourced, energetically aligned gemstones curated to resonate with your highest vibration.
          </p>
          <div className="pt-8 flex flex-col sm:flex-row gap-4 justify-center">
            <Link
              to="/shop"
              className="px-10 py-4 border border-primary text-primary font-label-caps text-label-caps hover:bg-primary hover:text-on-primary transition-all duration-500 tracking-widest active:scale-95"
            >
              EXPLORE COLLECTIONS
            </Link>
            <Link
              to="/philosophy"
              className="px-10 py-4 bg-primary-container/10 border border-transparent text-primary font-label-caps text-label-caps hover:border-primary transition-all duration-500 tracking-widest active:scale-95"
            >
              OUR PHILOSOPHY
            </Link>
          </div>
        </div>
      </section>

      {/* Trust strip: from published content blocks */}
      {trustItems.length > 0 && (
        <section className="py-12 px-margin-mobile md:px-margin-desktop bg-white border-y border-outline-variant/30">
          <div className="max-w-7xl mx-auto flex flex-wrap justify-center gap-x-16 gap-y-6">
            {trustItems.map((item) => (
              <div key={item.label} className="flex items-center gap-3">
                <span className="material-symbols-outlined text-primary">{item.icon}</span>
                <span className="font-label-caps text-label-caps text-secondary uppercase tracking-widest">
                  {item.label}
                </span>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* The Avna Story */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-white">
        <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-2 gap-gutter items-center">
          <div className="relative aspect-[4/5] overflow-hidden rounded-lg shadow-sm bg-surface-container-low" />
          <div className="space-y-10 md:pl-16">
            <div className="space-y-4">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">THE UNIQUE PATH</span>
              <h2 className="font-display-lg text-display-lg text-on-surface">Ancient Wisdom, Modern Elegance</h2>
            </div>
            <div className="space-y-6 text-secondary font-body-lg text-body-lg leading-relaxed">
              <p>
                Avna Gems was born from the belief that jewelry should be as profound as the person wearing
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

      {/* Sacred Curations: bento grid populated from real collections */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
        <div className="max-w-7xl mx-auto mb-16 text-center">
          <h2 className="font-display-lg text-display-lg text-on-surface">Sacred Curations</h2>
          <div className="w-24 h-px bg-primary mx-auto mt-6" />
        </div>
        {collections.length > 0 && (
          <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-12 gap-gutter h-auto md:h-[800px]">
            {collections.map((collection, index) => (
              <Link
                key={collection.id}
                to={`/collections/${collection.slug}`}
                className={`${BENTO_SPANS[index % BENTO_SPANS.length]} relative group overflow-hidden rounded-lg bg-surface-container-low min-h-[240px]`}
              >
                <div className="absolute inset-0 bg-black/10 group-hover:bg-black/20 transition-colors" />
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
              <div className="grid grid-cols-2 gap-4">
                <div className="p-4 border border-outline-variant/50 rounded-lg flex items-center gap-3">
                  <span className="material-symbols-outlined text-primary">favorite</span>
                  <span className="font-label-caps text-[10px] text-secondary uppercase">Heart Resonance</span>
                </div>
                <div className="p-4 border border-outline-variant/50 rounded-lg flex items-center gap-3">
                  <span className="material-symbols-outlined text-primary">shield</span>
                  <span className="font-label-caps text-[10px] text-secondary uppercase">Aura Protection</span>
                </div>
              </div>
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

      {/* Existing collection-type rails */}
      {rails.map((rail) => (
        <section key={rail.heading} className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
          <div className="max-w-7xl mx-auto flex justify-between items-end mb-16">
            <h2 className="font-display-lg text-display-lg text-on-surface">{rail.heading}</h2>
            <Link
              to={`/collections/${rail.slug}`}
              className="font-label-caps text-label-caps text-secondary hover:text-primary border-b border-secondary/20 pb-1"
            >
              View {rail.collectionName} &rarr;
            </Link>
          </div>
          <div className="max-w-7xl mx-auto grid grid-cols-2 md:grid-cols-4 gap-gutter">
            {rail.products.map((p) => (
              <ProductCard key={p.id} product={p} />
            ))}
          </div>
        </section>
      ))}

      {/* Gems & Soul blog rail: static/decorative */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-surface-container-low">
        <div className="max-w-7xl mx-auto flex justify-between items-end mb-16">
          <div className="space-y-4">
            <span className="font-label-caps text-label-caps text-primary tracking-widest">ENLIGHTENMENT</span>
            <h2 className="font-display-lg text-display-lg text-on-surface">Gems &amp; Soul</h2>
          </div>
          <span className="font-label-caps text-label-caps text-secondary border-b border-secondary/20 pb-1 hidden md:block">
            EXPLORE THE JOURNAL
          </span>
        </div>
        <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-3 gap-gutter">
          {BLOG_POSTS.map((post) => (
            <div key={post.title} className="group cursor-pointer">
              <div className="relative aspect-[3/4] overflow-hidden rounded-lg mb-6 bg-surface-container-high">
                <div className="absolute top-4 left-4 glass-effect px-3 py-1 rounded-full text-[10px] font-label-caps text-on-surface">
                  {post.category}
                </div>
              </div>
              <h3 className="font-headline-md text-headline-md mb-2">{post.title}</h3>
              <p className="text-secondary font-body-md line-clamp-2">{post.excerpt}</p>
            </div>
          ))}
        </div>
      </section>

      {/* Soulstars testimonial: from published content blocks */}
      {testimonial && (
        <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-white relative overflow-hidden">
          <div className="max-w-4xl mx-auto text-center space-y-12">
            <span className="material-symbols-outlined text-primary-container text-5xl">format_quote</span>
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

      {/* FAQ: from published content blocks */}
      {faqs.length > 0 && (
        <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
          <div className="max-w-4xl mx-auto">
            <div className="mb-16 text-center">
              <span className="font-label-caps text-label-caps text-primary tracking-widest">GUIDANCE</span>
              <h2 className="font-display-lg text-display-lg text-on-surface mt-4">Frequently Asked Questions</h2>
              <div className="w-24 h-px bg-primary mx-auto mt-6" />
            </div>
            <div className="divide-y divide-outline-variant/30 border-y border-outline-variant/30">
              {faqs.map((faq) => (
                <details key={faq.question} className="group py-6">
                  <summary className="flex justify-between items-center cursor-pointer list-none">
                    <h3 className="font-headline-md text-headline-md text-on-surface pr-8">{faq.question}</h3>
                    <span className="material-symbols-outlined text-primary transition-transform group-open:rotate-180">
                      expand_more
                    </span>
                  </summary>
                  <p className="font-body-lg text-body-lg text-secondary leading-relaxed pt-4">{faq.answer}</p>
                </details>
              ))}
            </div>
          </div>
        </section>
      )}

      {/* Join the Soul Circle newsletter: inert form */}
      <section className="py-24 px-margin-mobile md:px-margin-desktop bg-on-background text-white text-center">
        <div className="max-w-2xl mx-auto space-y-10">
          <h2 className="font-display-lg text-display-lg">Join the Soul Circle</h2>
          <p className="font-body-lg text-body-lg opacity-80">
            Receive moon cycle insights, rare gemstone alerts, and early access to bespoke openings.
          </p>
          <form
            className="flex flex-col md:flex-row gap-0 border-b border-white/30 pb-2"
            onSubmit={(e) => e.preventDefault()}
          >
            <input
              className="bg-transparent border-none focus:ring-0 w-full text-white font-label-caps py-4 placeholder:text-white/40"
              placeholder="YOUR EMAIL ADDRESS"
              type="email"
            />
            <button
              className="font-label-caps text-label-caps text-primary tracking-widest py-4 md:px-8 hover:text-white transition-colors"
              type="button"
            >
              SUBSCRIBE
            </button>
          </form>
        </div>
      </section>
    </div>
  )
}
