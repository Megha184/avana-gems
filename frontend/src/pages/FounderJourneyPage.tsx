import { Link } from 'react-router-dom'
import { FounderCarousel } from '../components/FounderCarousel'

const MILESTONES = [
  {
    year: 'The Question',
    title: 'A Search That Started With Herself',
    body: 'Long before Avana Gems existed, Elowen was simply looking for something to steady her own life — a period of burnout and disconnection that no amount of achievement seemed to fix. She started studying gemology and ancient spiritual practices not to build a business, but to understand herself.',
  },
  {
    year: 'The Journey',
    title: 'Following the Stones',
    body: 'What began as personal study turned into years of travel — sitting with artisanal miners, learning provenance by hand, and separating genuine craft from marketing. She kept only what she could trace back to its source and vouch for herself.',
  },
  {
    year: 'The Shift',
    title: 'How the Stones Changed Her',
    body: "Elowen describes the change as quiet rather than dramatic: more presence, less noise, a steadier relationship with her own intentions. She didn't set out to be transformed — the practice of choosing each stone with care did that on its own.",
  },
  {
    year: 'The Purpose',
    title: 'Wanting the Same for Others',
    body: 'Avana Gems exists because Elowen wanted other people to have access to that same care — stones chosen with intention, sourced ethically, and blessed before they reach you — so the same quiet shift might be possible for someone else.',
  },
]

export function FounderJourneyPage() {
  return (
    <div className="bg-cream-bg text-on-surface overflow-x-hidden">
      <section className="relative min-h-[60vh] flex items-center justify-center overflow-hidden bg-primary">
        <div className="absolute inset-0 z-0">
          <img src="/scenes/hero.jpg" alt="" className="w-full h-full object-cover opacity-70" aria-hidden="true" />
          <div className="absolute inset-0 bg-gradient-to-b from-primary/60 via-primary/30 to-primary/70" />
        </div>
        <div className="relative z-10 text-center px-margin-mobile">
          <span className="font-label-caps text-label-caps text-pearl-white tracking-[0.4em] uppercase block mb-4">
            Her Journey
          </span>
          <h1 className="font-display-lg text-display-lg md:text-[64px] text-pearl-white drop-shadow-2xl">
            The Story Behind Avana Gems
          </h1>
        </div>
      </section>

      <section className="relative bg-surface-container-low overflow-hidden">
        <div className="grid grid-cols-1 md:grid-cols-2 items-stretch min-h-[600px]">
          <div className="relative order-2 md:order-1 flex flex-col justify-center px-margin-mobile md:px-margin-desktop py-16 z-10">
            <div className="max-w-xl">
              <span className="font-label-caps text-label-caps text-primary mb-4 block">MEET ELOWEN VANCE</span>
              <p className="font-body-lg text-body-lg text-secondary leading-relaxed italic mb-6">
                "I didn't set out to build a company. I set out to feel like myself again — the stones just happened
                to be how I got there."
              </p>
              <p className="font-body-md text-body-md text-on-surface">
                Avana Gems is the result of that search: a studio built on the belief that the jewellery we wear should
                carry the same intention we bring to the rest of our lives.
              </p>
            </div>
          </div>
          <div className="relative order-1 md:order-2 h-full min-h-[400px] flex items-center justify-center p-8">
            <FounderCarousel />
          </div>
        </div>
      </section>

      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
        <div className="max-w-4xl mx-auto space-y-16">
          {MILESTONES.map((milestone, index) => (
            <div key={milestone.title} className="grid grid-cols-1 md:grid-cols-[140px_1fr] gap-6 md:gap-12">
              <div className="flex md:flex-col items-center md:items-start gap-4">
                <span className="font-display-lg text-display-lg text-primary/30">
                  {String(index + 1).padStart(2, '0')}
                </span>
                <span className="font-label-caps text-label-caps text-primary tracking-widest uppercase">
                  {milestone.year}
                </span>
              </div>
              <div className="space-y-3">
                <h2 className="font-headline-lg text-headline-lg text-on-surface">{milestone.title}</h2>
                <p className="font-body-lg text-body-lg text-secondary leading-relaxed">{milestone.body}</p>
              </div>
            </div>
          ))}
        </div>
      </section>

      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-primary text-pearl-white text-center">
        <div className="max-w-2xl mx-auto space-y-8">
          <h2 className="font-display-lg text-display-lg">Find the Stone That Meets You Where You Are</h2>
          <p className="font-body-lg text-body-lg opacity-90">
            Explore the philosophy and craftsmanship behind every piece, or go straight to the collections.
          </p>
          <div className="flex flex-col sm:flex-row gap-4 justify-center">
            <Link
              to="/philosophy"
              className="px-10 py-4 bg-pearl-white text-primary font-label-caps text-label-caps tracking-widest hover:bg-primary-fixed transition-colors duration-300"
            >
              OUR PHILOSOPHY
            </Link>
            <Link
              to="/shop"
              className="px-10 py-4 border border-pearl-white text-pearl-white font-label-caps text-label-caps hover:bg-pearl-white hover:text-primary transition-all duration-500 tracking-widest"
            >
              EXPLORE COLLECTIONS
            </Link>
          </div>
        </div>
      </section>
    </div>
  )
}
