import { Link } from 'react-router-dom'

const COLUMN_HEADING_CLASS = 'font-label-caps text-label-caps text-primary tracking-widest'
const COLUMN_LINK_CLASS =
  'text-on-surface-variant hover:text-primary hover:translate-x-1 transition-all duration-300 inline-block'

// These destinations do not have real pages yet. We keep them as anchors (href="#")
// for now but suppress the default jump-to-top so the footer isn't jarring to use.
// TODO: needs a real page — wire each to its route once the page exists.
const preventJump = (e: React.MouseEvent<HTMLAnchorElement>) => e.preventDefault()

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
            {/* TODO: needs a real page — no external social destinations wired yet. */}
            <a className="text-secondary hover:text-primary transition-colors" href="#" onClick={preventJump} aria-label="Avana Gems on the web">
              <span className="material-symbols-outlined">public</span>
            </a>
            <a className="text-secondary hover:text-primary transition-colors" href="#" onClick={preventJump} aria-label="Avana Gems on social">
              <span className="material-symbols-outlined">camera</span>
            </a>
          </div>
        </div>

        <div className="space-y-6">
          <h4 className={COLUMN_HEADING_CLASS}>THE SANCTUARY</h4>
          <ul className="space-y-3 font-body-md text-body-md">
            {/* TODO: needs a real page — no route exists for these yet. */}
            <li><a className={COLUMN_LINK_CLASS} href="#" onClick={preventJump}>Ethics & Sourcing</a></li>
            <li><a className={COLUMN_LINK_CLASS} href="#" onClick={preventJump}>Shipping & Returns</a></li>
            <li><a className={COLUMN_LINK_CLASS} href="#" onClick={preventJump}>Privacy Rituals</a></li>
            <li><a className={COLUMN_LINK_CLASS} href="#" onClick={preventJump}>Contact Sanctuary</a></li>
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
