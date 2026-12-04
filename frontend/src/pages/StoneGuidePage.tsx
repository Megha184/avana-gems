import { Link, useParams } from 'react-router-dom'
import { NotFoundPage } from './NotFoundPage'

type StoneEntry = {
  slug: string
  name: string
  number: string
  image: string
  tagline: string
  body: string[]
  collectionSlug: string
}

const STONES: StoneEntry[] = [
  {
    slug: 'protection',
    name: 'Protection Stones',
    number: '01',
    image: '/scenes/philo-1.jpg',
    tagline: 'Ethically sourced, chosen to shield your energy',
    body: [
      'Protection stones are gathered only from mines that respect both the earth and the people who work it — no stone enters our atelier without a traceable, conflict-free origin.',
      'Worn close to the skin, these gems are believed to form a quiet barrier against negativity, steadying your energy as you move through a demanding day.',
    ],
    collectionSlug: 'protection',
  },
  {
    slug: 'k2-jasper',
    name: 'K2 Jasper',
    number: '02',
    image: '/scenes/philo-2.jpg',
    tagline: 'Rare azurite-in-granite, cleansed before it reaches you',
    body: [
      'K2 Jasper is one of the rarest stones we carry — a granite matrix flecked with azurite, found only in the foothills of Pakistan’s K2 mountain.',
      'Every piece is cleansed of previous energies with smoke, sound, and moonlight before it is set, so what reaches you is calm, clear, and entirely its own.',
    ],
    collectionSlug: 'k2-jasper',
  },
  {
    slug: 'tiger-eye',
    name: "Tiger's Eye",
    number: '03',
    image: '/scenes/philo-3.jpg',
    tagline: 'Golden bands set with sacred geometry',
    body: [
      "Tiger's Eye is prized for its shifting golden bands — a stone long associated with focus, courage, and quiet confidence.",
      'Our settings use sacred geometry to frame the stone’s natural chatoyance, amplifying rather than hiding its vibration.',
    ],
    collectionSlug: 'tiger-eye',
  },
  {
    slug: 'rose-quartz',
    name: 'Rose Quartz',
    number: '04',
    image: '/scenes/philo-4.jpg',
    tagline: 'Blessed with an intention before it leaves our hands',
    body: [
      'Rose Quartz is the stone of the heart — soft, pink, and traditionally worn as an aid to love, self-compassion, and emotional healing.',
      'Every finished piece is blessed with an intention aligned with its wearer’s path before it ever leaves our studio.',
    ],
    collectionSlug: 'rose-quartz',
  },
]

export function StoneGuidePage() {
  const { slug } = useParams()
  const stone = STONES.find((s) => s.slug === slug)

  if (!stone) {
    return <NotFoundPage />
  }

  return (
    <div className="bg-cream-bg text-on-surface">
      <section className="relative min-h-[50vh] flex items-center justify-center overflow-hidden bg-primary">
        <div className="absolute inset-0 z-0">
          <img src={stone.image} alt="" className="w-full h-full object-cover opacity-70" aria-hidden="true" />
          <div className="absolute inset-0 bg-gradient-to-b from-primary/60 via-primary/30 to-primary/70" />
        </div>
        <div className="relative z-10 text-center px-margin-mobile">
          <span className="font-label-caps text-label-caps text-pearl-white tracking-[0.3em] uppercase block mb-4">
            Stage {stone.number}
          </span>
          <h1 className="font-display-lg text-display-lg md:text-6xl text-pearl-white drop-shadow-2xl">
            {stone.name}
          </h1>
        </div>
      </section>

      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
        <div className="max-w-3xl mx-auto space-y-8 text-center">
          <p className="font-headline-md text-headline-md text-primary italic">{stone.tagline}</p>
          <div className="space-y-6 text-secondary font-body-lg text-body-lg leading-relaxed text-left">
            {stone.body.map((paragraph) => (
              <p key={paragraph}>{paragraph}</p>
            ))}
          </div>
          <div className="pt-6 flex flex-col sm:flex-row gap-4 justify-center">
            <Link
              to={`/collections/${stone.collectionSlug}`}
              className="px-10 py-4 bg-on-background text-white font-label-caps text-label-caps hover:bg-primary transition-all duration-500 tracking-widest active:scale-95"
            >
              SHOP THIS STONE
            </Link>
            <Link
              to="/philosophy"
              className="px-10 py-4 border border-primary text-primary font-label-caps text-label-caps hover:bg-primary hover:text-on-primary transition-all duration-500 tracking-widest active:scale-95"
            >
              BACK TO OUR PHILOSOPHY
            </Link>
          </div>
        </div>
      </section>
    </div>
  )
}
