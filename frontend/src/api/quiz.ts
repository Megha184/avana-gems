import { api } from './client'

/**
 * Public quiz client, mirroring QuizController (`GET /api/quiz`,
 * `POST /api/quiz/submit`). Both endpoints are unauthenticated. The option
 * `resultKey` scoring mapping is intentionally not exposed by the read model.
 */

export interface QuizOption {
  id: number
  label: string
}

export interface QuizQuestion {
  id: number
  prompt: string
  options: QuizOption[]
}

export interface Quiz {
  questions: QuizQuestion[]
}

export interface QuizResult {
  resultKey: string
  title: string
  description: string
  ctaLabel: string | null
  ctaHref: string | null
  imageUrl: string | null
}

export interface QuizAnswer {
  questionId: number
  optionId: number
}

export function getQuiz(): Promise<Quiz> {
  return api<Quiz>('/api/quiz')
}

export function submitQuiz(answers: QuizAnswer[], email?: string): Promise<QuizResult> {
  return api<QuizResult>('/api/quiz/submit', {
    method: 'POST',
    body: { answers, email: email && email.trim() ? email.trim() : undefined },
  })
}
