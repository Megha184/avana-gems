import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import {
  getQuiz,
  submitQuiz,
  type Quiz,
  type QuizAnswer,
  type QuizResult,
} from '../api/quiz'

type Phase = 'loading' | 'error' | 'questions' | 'email' | 'submitting' | 'result'

export function QuizPage() {
  const location = useLocation()
  const [quiz, setQuiz] = useState<Quiz | null>(null)
  const [phase, setPhase] = useState<Phase>('loading')
  const [step, setStep] = useState(0)
  const [answers, setAnswers] = useState<Record<number, number>>({})
  const [email, setEmail] = useState('')
  const [emailError, setEmailError] = useState<string | null>(null)
  const [result, setResult] = useState<QuizResult | null>(null)

  const loadQuiz = useCallback(() => {
    setPhase('loading')
    setStep(0)
    setAnswers({})
    setEmail('')
    setEmailError(null)
    setResult(null)
    let cancelled = false
    getQuiz()
      .then((fetched) => {
        if (cancelled) return
        if (!fetched.questions.length) {
          setPhase('error')
          return
        }
        setQuiz(fetched)
        setPhase('questions')
      })
      .catch(() => {
        if (!cancelled) setPhase('error')
      })
    return () => {
      cancelled = true
    }
  }, [])

  useEffect(() => {
    return loadQuiz()
  }, [loadQuiz, location.key])

  const questions = quiz?.questions ?? []
  const current = questions[step]
  const progress = questions.length ? Math.round((step / questions.length) * 100) : 0

  const answerList = useMemo<QuizAnswer[]>(
    () =>
      Object.entries(answers).map(([questionId, optionId]) => ({
        questionId: Number(questionId),
        optionId,
      })),
    [answers],
  )

  function choose(questionId: number, optionId: number) {
    const next = { ...answers, [questionId]: optionId }
    setAnswers(next)
    if (step + 1 < questions.length) {
      setStep(step + 1)
    } else {
      setPhase('email')
    }
  }

  async function finish(overrideEmail?: string) {
    const targetEmail = (overrideEmail !== undefined ? overrideEmail : email).trim()
    setEmailError(null)
    if (targetEmail && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(targetEmail)) {
      setEmailError('Please enter a valid email address.')
      return
    }
    setPhase('submitting')
    try {
      const r = await submitQuiz(answerList, targetEmail)
      setResult(r)
      setPhase('result')
    } catch {
      setEmailError('Could not submit with that email. Please check it or click Skip.')
      setPhase('email')
    }
  }

  return (
    <div className="bg-cream-bg min-h-[70vh]">
      <section className="py-section-gap px-margin-mobile md:px-margin-desktop">
        <div className="max-w-2xl mx-auto">
          <div className="text-center mb-12 space-y-4">
            <span className="font-label-caps text-label-caps tracking-[0.3em] text-primary uppercase block">
              Find Your Gemstone
            </span>
            <h1 className="font-display-lg text-display-lg text-on-surface">The Gemstone Quiz</h1>
            <div className="w-24 h-px bg-primary mx-auto" />
          </div>

          {phase === 'loading' && (
            <p className="text-center text-secondary font-body-lg">Preparing your quiz…</p>
          )}

          {phase === 'error' && (
            <div className="text-center space-y-6">
              <p className="text-secondary font-body-lg">
                We couldn&rsquo;t load the quiz right now. Please try again in a moment.
              </p>
              <div className="flex flex-col sm:flex-row gap-4 justify-center">
                <button
                  type="button"
                  onClick={loadQuiz}
                  className="px-10 py-4 bg-on-background text-white font-label-caps text-label-caps tracking-widest hover:bg-primary transition-colors"
                >
                  TRY AGAIN
                </button>
                <Link
                  to="/shop"
                  className="inline-block px-10 py-4 border border-primary text-primary font-label-caps text-label-caps tracking-widest hover:bg-primary hover:text-on-primary transition-colors"
                >
                  EXPLORE THE SHOP
                </Link>
              </div>
            </div>
          )}

          {phase === 'questions' && current && (
            <div className="space-y-10">
              <div>
                <div className="flex justify-between font-label-caps text-label-caps text-secondary mb-2">
                  <span>
                    Question {step + 1} of {questions.length}
                  </span>
                  <span>{progress}%</span>
                </div>
                <div className="w-full h-1 bg-outline-variant/30 rounded-full overflow-hidden">
                  <div
                    className="h-full bg-primary transition-all duration-500"
                    style={{ width: `${progress}%` }}
                  />
                </div>
              </div>

              <h2 className="font-headline-md text-headline-md text-on-surface text-center">
                {current.prompt}
              </h2>

              <div className="grid grid-cols-1 gap-4">
                {current.options.map((option) => (
                  <button
                    key={option.id}
                    onClick={() => choose(current.id, option.id)}
                    className={`w-full text-left px-6 py-5 border transition-all duration-300 font-body-lg ${
                      answers[current.id] === option.id
                        ? 'border-primary bg-white text-on-surface'
                        : 'border-outline-variant/40 bg-white/60 text-secondary hover:border-primary hover:text-on-surface'
                    }`}
                  >
                    {option.label}
                  </button>
                ))}
              </div>

              {step > 0 && (
                <button
                  onClick={() => setStep(step - 1)}
                  className="font-label-caps text-label-caps text-secondary tracking-widest underline underline-offset-8"
                >
                  ← BACK
                </button>
              )}
            </div>
          )}

          {phase === 'email' && (
            <div className="space-y-8 text-center">
              <h2 className="font-headline-md text-headline-md text-on-surface">
                Where should we send your result?
              </h2>
              <p className="text-secondary font-body-lg">
                Optional — add your email for your result and gemstone care tips. You can skip straight to it.
              </p>
              <input
                type="email"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value)
                  if (emailError) setEmailError(null)
                }}
                placeholder="you@email.com"
                aria-invalid={emailError ? true : undefined}
                className="w-full max-w-md mx-auto block bg-white border border-outline-variant/40 px-6 py-4 font-body-lg text-on-surface focus:border-primary focus:ring-0"
              />
              {emailError && (
                <p role="alert" className="text-sm text-error font-body-md">
                  {emailError}
                </p>
              )}
              <div className="flex flex-col sm:flex-row gap-4 justify-center pt-2">
                <button
                  type="button"
                  onClick={() => void finish()}
                  className="px-10 py-4 bg-on-background text-white font-label-caps text-label-caps tracking-widest hover:bg-primary transition-colors active:scale-95"
                >
                  REVEAL MY GEMSTONE
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setEmail('')
                    setEmailError(null)
                    void finish('')
                  }}
                  className="px-10 py-4 border border-primary text-primary font-label-caps text-label-caps tracking-widest hover:bg-primary hover:text-on-primary transition-colors"
                >
                  SKIP
                </button>
              </div>
            </div>
          )}

          {phase === 'submitting' && (
            <p className="text-center text-secondary font-body-lg">Reading your energy…</p>
          )}

          {phase === 'result' && result && (
            <div className="text-center space-y-8">
              {result.imageUrl && (
                <img
                  src={result.imageUrl}
                  alt={result.title}
                  className="w-40 h-40 object-cover rounded-full mx-auto shadow-sm"
                  loading="lazy"
                />
              )}
              <span className="font-label-caps text-label-caps tracking-[0.3em] text-primary uppercase block">
                Your gemstone
              </span>
              <h2 className="font-display-lg text-display-lg text-on-surface">{result.title}</h2>
              <p className="font-body-lg text-body-lg text-secondary max-w-xl mx-auto">
                {result.description}
              </p>
              <div className="flex flex-col sm:flex-row gap-4 justify-center pt-4">
                {result.ctaHref && (
                  <Link
                    to={result.ctaHref}
                    className="px-10 py-4 bg-on-background text-white font-label-caps text-label-caps tracking-widest hover:bg-primary transition-colors active:scale-95"
                  >
                    {result.ctaLabel ?? 'SHOP THIS GEMSTONE'}
                  </Link>
                )}
                <button
                  onClick={() => {
                    setAnswers({})
                    setStep(0)
                    setResult(null)
                    setEmail('')
                    setPhase('questions')
                  }}
                  className="px-10 py-4 border border-primary text-primary font-label-caps text-label-caps tracking-widest hover:bg-primary hover:text-on-primary transition-colors"
                >
                  RETAKE QUIZ
                </button>
              </div>
            </div>
          )}
        </div>
      </section>
    </div>
  )
}
