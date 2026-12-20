import { Link } from 'react-router-dom'

const COLUMN_HEADING_CLASS = 'font-label-caps text-label-caps text-primary tracking-widest'
const COLUMN_LINK_CLASS =
  'text-on-surface-variant hover:text-primary hover:translate-x-1 transition-all duration-300 inline-block'

export function Footer() {
  return (
    <footer className="bg-surface-container-highest border-t border-outline-variant/10">
      <div className="max-w-7xl mx-auto grid grid-cols-1 md:grid-cols-4 gap-gutter px-margin-mobile md:px-margin-desktop py-section-gap">
        <div className="space-y-6">
          <div className="font-headline-lg text-headline-lg text-primary uppercase tracking-widest">
            AVANA GEMS
          </div>
          <p className="font-body-md text-body-md text-on-surface-variant max-w-xs">
            Elevating human vibration through the artistry of earth&apos;s most sacred treasures.
          </p>
          <div className="flex gap-4">
            <Link className="text-secondary hover:text-primary transition-colors" to="/philosophy" aria-label="Avana Gems Philosophy">
              <span className="material-symbols-outlined" aria-hidden="true">public</span>
            </Link>
            <a
              className="text-secondary hover:text-primary transition-colors"
              href="https://www.instagram.com/avanagems/"
              target="_blank"
              rel="noopener noreferrer"
              aria-label="Avana Gems on Instagram"
            >
              <span className="material-symbols-outlined" aria-hidden="true">camera</span>
            </a>
          </div>
        </div>

        <div className="space-y-6">
          <h4 className={COLUMN_HEADING_CLASS}>THE SANCTUARY</h4>
          <ul className="space-y-3 font-body-md text-body-md">
            <li><Link className={COLUMN_LINK_CLASS} to="/philosophy">Ethics &amp; Sourcing</Link></li>
            <li><Link className={COLUMN_LINK_CLASS} to="/shipping-returns">Shipping &amp; Returns</Link></li>
            <li><Link className={COLUMN_LINK_CLASS} to="/privacy">Privacy Policy</Link></li>
            <li><Link className={COLUMN_LINK_CLASS} to="/terms">Terms &amp; Conditions</Link></li>
            <li><Link className={COLUMN_LINK_CLASS} to="/contact">Contact Us</Link></li>
          </ul>
        </div>

        <div className="space-y-6">
          <h4 className={COLUMN_HEADING_CLASS}>COLLECTIONS</h4>
          <ul className="space-y-3 font-body-md text-body-md">
            <li><Link className={COLUMN_LINK_CLASS} to="/shop">All Gemstones</Link></li>
            <li><Link className={COLUMN_LINK_CLASS} to="/shop">By Intention</Link></li>
            <li><Link className={COLUMN_LINK_CLASS} to="/shop">New Arrivals</Link></li>
          </ul>
        </div>

        <div className="space-y-6">
          <h4 className={COLUMN_HEADING_CLASS}>CONNECT</h4>
          <p className="font-body-md text-body-md text-on-surface-variant">
            Vibrate with us in the digital realm for daily inspiration and crystal rituals.
          </p>
          <div className="flex flex-col items-start gap-2.5">
            <a
              href="https://www.instagram.com/avanagems/"
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center gap-2 font-label-caps text-label-caps text-primary hover:underline underline-offset-4"
            >
              Instagram · @avanagems →
            </a>
            <a
              href="mailto:avanagems@gmail.com"
              className="font-body-md text-sm text-on-surface-variant hover:text-primary transition-colors"
            >
              avanagems@gmail.com
            </a>
            <Link
              to="/contact"
              className="font-label-caps text-label-caps text-secondary hover:text-primary underline underline-offset-4"
            >
              Send us a message
            </Link>
          </div>
        </div>
      </div>

      <div className="border-t border-outline-variant/10 py-8 px-margin-mobile md:px-margin-desktop text-center">
        <p className="font-label-caps text-[10px] text-secondary opacity-50">
          © Avana Gems. Crafted for the Divine Soul.
        </p>
      </div>
    </footer>
  )
}
