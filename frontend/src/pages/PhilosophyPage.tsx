import { Link } from 'react-router-dom'
import { FounderCarousel } from '../components/FounderCarousel'

const PROCESS_STAGES = [
  {
    number: '01',
    title: 'Ethical Sourcing',
    body: 'We only select stones mined with respect for the Earth and its guardians.',
    image: '/scenes/philo-1.jpg',
    to: '/stones/protection',
  },
  {
    number: '02',
    title: 'Sacred Cleansing',
    body: 'Each gem is cleansed of previous energies using smoke, sound, and moonlight.',
    image: '/scenes/philo-2.jpg',
    to: '/stones/k2-jasper',
  },
  {
    number: '03',
    title: 'Divine Design',
    body: "Settings use sacred geometry to amplify the stone's vibration.",
    image: '/scenes/philo-3.jpg',
    to: '/stones/tiger-eye',
  },
  {
    number: '04',
    title: 'Soul Blessing',
    body: "Every finished piece is blessed with an intention aligned with its wearer's path.",
    image: '/scenes/philo-4.jpg',
    to: '/stones/rose-quartz',
  },
]

const SUSTAINABILITY_TRIO = [
  {
    icon: 'eco',
    title: 'Earth-First Materials',
    body: 'Our gold is 100% recycled, and stones come from mines that prioritize ecological restoration.',
  },
  {
    icon: 'diversity_3',
    title: 'Human Centric',
    body: 'We partner directly with artisanal communities, ensuring fair wages and safe environments.',
  },
  {
    icon: 'all_inclusive',
    title: 'Circular Life',
    body: 'Every piece is timeless, durable, and repairable, resisting ephemeral trends.',
  },
]

const INTENTION_TILES = [
  { icon: 'self_improvement', label: 'Clarity' },
  { icon: 'favorite', label: 'Healing' },
  { icon: 'bolt', label: 'Power' },
  { icon: 'wb_sunny', label: 'Vitality' },
]

export function PhilosophyPage() {
  return (
    <div className="bg-cream-bg text-on-surface overflow-x-hidden">
      {/* Vision hero: "From Earth to Soul" */}
      <section className="relative min-h-[80vh] flex items-center justify-center overflow-hidden bg-primary">
        <div className="absolute inset-0 z-0">
          <img
            src="/scenes/hero.jpg"
            alt=""
            className="w-full h-full object-cover opacity-70"
            aria-hidden="true"
          />
          <div className="absolute inset-0 bg-gradient-to-b from-primary/60 via-primary/30 to-primary/70" />
        </div>
        <div className="relative z-10 text-center px-margin-mobile">
          <h1 className="font-display-lg text-display-lg md:text-[80px] text-pearl-white drop-shadow-2xl mb-4 tracking-tight">
            From Earth to Soul
          </h1>
          <p className="font-label-caps text-label-caps text-pearl-white tracking-[0.4em] uppercase">
            The Journey of Vibration
          </p>
          <div className="mt-12">
            <a
              className="inline-flex items-center gap-2 font-label-caps text-label-caps text-pearl-white border border-pearl-white px-8 py-4 hover:bg-pearl-white hover:text-primary transition-all duration-500"
              href="#process"
            >
              Explore the Alchemy <span className="material-symbols-outlined text-[16px]" aria-hidden="true">arrow_downward</span>
            </a>
          </div>
        </div>
      </section>

      {/* Alchemy of Intention: 4-stage process */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg" id="process">
        <div className="max-w-7xl mx-auto">
          <div className="text-center mb-24">
            <span className="font-label-caps text-label-caps text-primary tracking-widest mb-4 block">
              OUR MANIFESTATION
            </span>
            <h2 className="font-headline-lg text-headline-lg md:text-[48px] text-on-surface mb-6">
              Alchemy of Intention
            </h2>
            <p className="font-body-lg text-body-lg text-secondary max-w-2xl mx-auto">
              Every piece is more than jewellery; it is a spiritual anchor, crafted through four sacred stages of
              becoming.
            </p>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-4 gap-gutter">
            {PROCESS_STAGES.map((stage) => (
              <Link to={stage.to} className="group block" key={stage.title}>
                <div className="aspect-[4/5] bg-inverse-surface mb-6 overflow-hidden relative rounded-lg">
                  <img
                    src={stage.image}
                    alt={stage.title}
                    className="absolute inset-0 w-full h-full object-cover group-hover:scale-105 transition-transform duration-500"
                    loading="lazy"
                  />
                  <div className="absolute inset-0 bg-black/35 group-hover:bg-black/20 transition-colors" />
                  <div className="absolute top-4 left-4 font-display-lg text-display-lg text-white/90 drop-shadow">
                    {stage.number}
                  </div>
                </div>
                <h3 className="font-headline-md text-headline-md mb-2 group-hover:text-primary transition-colors">
                  {stage.title}
                </h3>
                <p className="font-body-md text-body-md text-secondary">{stage.body}</p>
              </Link>
            ))}
          </div>
        </div>
      </section>

      {/* Meet the Curator */}
      <section className="relative bg-surface-container-low overflow-hidden">
        <div className="grid grid-cols-1 md:grid-cols-2 items-stretch min-h-[700px]">
          <div className="relative order-2 md:order-1 flex flex-col justify-center px-margin-mobile md:px-margin-desktop py-16 z-10">
            <div className="max-w-xl">
              <span className="font-label-caps text-label-caps text-primary mb-4 block">THE VISIONARY</span>
              <h2 className="font-display-lg text-display-lg md:text-[56px] text-on-surface mb-8">Elowen Vance</h2>
              <p className="font-body-lg text-body-lg text-secondary mb-8 leading-relaxed italic">
                "Jewellery is the dialogue between the physical and the metaphysical."
              </p>
              <p className="font-body-md text-body-md text-on-surface mb-10">
                With over two decades of experience in gemology and ancient spiritual practices, Elowen hand-selects
                every stone that enters our atelier, ensuring each piece carries a story worth telling.
              </p>
              <Link
                to="/journey"
                className="inline-flex items-center gap-4 text-primary font-label-caps text-label-caps tracking-widest group"
              >
                Read Her Full Journey
                <span className="w-8 h-px bg-primary group-hover:w-12 transition-all duration-300" />
              </Link>
            </div>
          </div>
          <div className="relative order-1 md:order-2 h-full min-h-[400px] flex items-center justify-center p-8">
            <FounderCarousel />
          </div>
        </div>
      </section>

      {/* Conscious Luxury: sustainability trio */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-pearl-white">
        <div className="max-w-7xl mx-auto flex flex-col md:flex-row items-center gap-gutter">
          <div className="w-full md:w-1/2">
            <h2 className="font-headline-lg text-headline-lg mb-8">Conscious Luxury</h2>
            <div className="space-y-12">
              {SUSTAINABILITY_TRIO.map((item) => (
                <div className="flex gap-6" key={item.title}>
                  <span className="material-symbols-outlined text-primary text-[40px] shrink-0" aria-hidden="true">{item.icon}</span>
                  <div>
                    <h4 className="font-headline-md text-headline-md text-primary mb-2">{item.title}</h4>
                    <p className="font-body-md text-body-md text-secondary">{item.body}</p>
                  </div>
                </div>
              ))}
            </div>
          </div>
          <div className="w-full md:w-1/2 relative">
            <div className="aspect-square bg-surface-container rounded-full overflow-hidden p-12">
              <img
                src="/scenes/story.jpg"
                alt="Ethically sourced gemstones and recycled gold"
                className="w-full h-full rounded-full object-cover"
                loading="lazy"
              />
            </div>
            <div className="absolute -bottom-6 -left-6 bg-pearl-white shadow-xl px-6 py-4 border border-outline-variant/30 flex items-center gap-3">
              <span className="w-3 h-3 bg-emerald-accent rounded-full animate-pulse" />
              <span className="font-label-caps text-label-caps text-primary">Conflict-Free Certified</span>
            </div>
          </div>
        </div>
      </section>

      {/* Find Your Stone: intention tiles (decorative, link to /shop) */}
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-primary text-pearl-white">
        <div className="max-w-4xl mx-auto text-center">
          <span className="font-label-caps text-label-caps text-primary-fixed mb-6 block">PERSONAL RESONANCE</span>
          <h2 className="font-display-lg text-display-lg mb-8">What does your soul seek today?</h2>
          <p className="font-body-lg text-body-lg mb-12 opacity-90">
            Explore our collections aligned with your current energetic frequency.
          </p>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4 mb-12">
            {INTENTION_TILES.map((tile) => (
              <Link
                to="/shop"
                className="group p-6 border border-pearl-white/20 hover:bg-pearl-white hover:text-primary transition-all duration-300"
                key={tile.label}
              >
                <span className="material-symbols-outlined mb-2 block" aria-hidden="true">{tile.icon}</span>
                <span className="font-label-caps text-label-caps">{tile.label}</span>
              </Link>
            ))}
          </div>
          <Link
            to="/shop"
            className="inline-block bg-pearl-white text-primary font-label-caps text-label-caps px-12 py-5 tracking-widest hover:bg-primary-fixed transition-colors duration-300 shadow-lg"
          >
            EXPLORE THE COLLECTIONS
          </Link>
        </div>
      </section>
    </div>
  )
}
