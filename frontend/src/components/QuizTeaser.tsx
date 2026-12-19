import { Link } from 'react-router-dom'

/**
 * Homepage teaser for the gemstone quiz. Deliberately light — it does not load
 * the full quiz inline (protects landing-page load); it links into /quiz.
 */
export function QuizTeaser() {
  return (
    <section className="py-section-gap px-margin-mobile md:px-margin-desktop bg-cream-bg">
      <div className="max-w-4xl mx-auto text-center bg-white rounded-lg shadow-sm px-8 py-16 space-y-8">
        <span className="material-symbols-outlined text-primary-container text-5xl" aria-hidden="true">diamond</span>
        <div className="space-y-4">
          <span className="font-label-caps text-label-caps tracking-[0.3em] text-primary uppercase block">
            Find Your Gemstone
          </span>
          <h2 className="font-display-lg text-display-lg text-on-surface">
            Which stone is calling you?
          </h2>
          <p className="font-body-lg text-body-lg text-secondary max-w-xl mx-auto">
            Answer five short questions and discover the gemstone aligned with your energy — in under a minute.
          </p>
        </div>
        <Link
          to="/quiz"
          className="inline-block px-10 py-4 bg-on-background text-white font-label-caps text-label-caps tracking-widest hover:bg-primary transition-all duration-500 active:scale-95"
        >
          TAKE THE QUIZ
        </Link>
      </div>
    </section>
  )
}
