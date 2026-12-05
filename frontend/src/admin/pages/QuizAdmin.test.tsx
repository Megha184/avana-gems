// @vitest-environment jsdom
import '@testing-library/jest-dom/vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { QuizAdmin } from './QuizAdmin'
import * as quizApi from '../../api/admin/quiz'
import type { AdminQuestion, AdminResult, SubmissionDto } from '../../api/admin/quiz'
import { ApiClientError } from '../../api/client'

const question1: AdminQuestion = {
  id: 1,
  prompt: 'What draws you in first?',
  sortOrder: 0,
  active: true,
  options: [
    { id: 1, label: 'A calming glow', resultKey: 'ROSE_QUARTZ', sortOrder: 0 },
    { id: 2, label: 'A bold sparkle', resultKey: 'PYRITE', sortOrder: 1 },
  ],
}

const result1: AdminResult = {
  id: 1,
  resultKey: 'ROSE_QUARTZ',
  title: 'Rose Quartz',
  description: 'The stone of unconditional love.',
  ctaLabel: 'Shop Rose Quartz',
  ctaHref: '/collections/rose-quartz',
  imageUrl: null,
  sortOrder: 0,
  active: true,
}

const submission1: SubmissionDto = {
  id: 1,
  resultKey: 'ROSE_QUARTZ',
  email: 'jane@example.com',
  createdAt: '2026-01-01T00:00:00Z',
}

beforeEach(() => {
  vi.spyOn(quizApi, 'getAdminQuizConfig').mockResolvedValue({
    questions: [question1],
    results: [result1],
  })
  vi.spyOn(quizApi, 'listQuizSubmissions').mockResolvedValue([submission1])
  vi.spyOn(quizApi, 'upsertQuizQuestion').mockResolvedValue(undefined)
  vi.spyOn(quizApi, 'deleteQuizQuestion').mockResolvedValue(undefined)
  vi.spyOn(quizApi, 'upsertQuizResult').mockResolvedValue(undefined)
  vi.spyOn(quizApi, 'deleteQuizResult').mockResolvedValue(undefined)
})

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

describe('QuizAdmin', () => {
  it('lists questions and results with their status', async () => {
    render(<QuizAdmin />)

    await waitFor(() => expect(screen.getByText('What draws you in first?')).toBeInTheDocument())
    expect(screen.getByText('Rose Quartz')).toBeInTheDocument()
    expect(screen.getAllByText('Active').length).toBeGreaterThan(0)
  })

  it('shows recent submissions', async () => {
    render(<QuizAdmin />)
    await waitFor(() => expect(screen.getByText('jane@example.com')).toBeInTheDocument())
    // "ROSE_QUARTZ" also appears in the question's option -> result-key text and
    // the results table's "Result key" column, so scope to the submissions row.
    const submissionRow = screen.getByText('jane@example.com').closest('tr')
    expect(submissionRow).not.toBeNull()
    expect(submissionRow).toHaveTextContent('ROSE_QUARTZ')
  })

  it('creates a question with an option through the client and refetches the config', async () => {
    render(<QuizAdmin />)
    await waitFor(() => expect(screen.getByText('What draws you in first?')).toBeInTheDocument())
    expect(quizApi.getAdminQuizConfig).toHaveBeenCalledTimes(1)

    await userEvent.type(screen.getByLabelText(/^prompt$/i), 'Which color calls to you?')
    await userEvent.type(screen.getByLabelText(/option label/i), 'Deep green')
    // "Result key" is also a label in the separate Results form below, so
    // disambiguate: the question option's field renders first in the DOM.
    await userEvent.type(screen.getAllByLabelText(/^result key$/i)[0], 'JADE')
    await userEvent.click(screen.getByRole('button', { name: /add question/i }))

    await waitFor(() =>
      expect(quizApi.upsertQuizQuestion).toHaveBeenCalledWith(
        expect.objectContaining({
          id: null,
          prompt: 'Which color calls to you?',
          options: [expect.objectContaining({ label: 'Deep green', resultKey: 'JADE' })],
        }),
      ),
    )
    await waitFor(() => expect(quizApi.getAdminQuizConfig).toHaveBeenCalledTimes(2))
  })

  it('shows a client-side validation message and does not call the API when the prompt is empty', async () => {
    render(<QuizAdmin />)
    await waitFor(() => expect(screen.getByText('What draws you in first?')).toBeInTheDocument())

    await userEvent.click(screen.getByRole('button', { name: /add question/i }))

    expect(await screen.findByText(/prompt is required/i)).toBeInTheDocument()
    expect(quizApi.upsertQuizQuestion).not.toHaveBeenCalled()
  })

  it('shows a server error message and preserves the result form input', async () => {
    vi.spyOn(quizApi, 'upsertQuizResult').mockRejectedValue(
      new ApiClientError('RESULT_KEY_TAKEN', 'A result with this key already exists.', 409),
    )
    render(<QuizAdmin />)
    await waitFor(() => expect(screen.getByText('Rose Quartz')).toBeInTheDocument())

    // "Result key" also labels the question option field above the Results
    // form, so disambiguate: the Results form's field renders second in the DOM.
    const resultKeyInput = screen.getAllByLabelText(/^result key$/i)[1]
    await userEvent.type(resultKeyInput, 'PYRITE')
    await userEvent.type(screen.getByLabelText(/^title$/i), 'Pyrite')
    await userEvent.type(screen.getByLabelText(/^description$/i), 'The stone of willpower.')
    await userEvent.click(screen.getByRole('button', { name: /add result/i }))

    await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument())
    expect(screen.getByRole('alert')).toHaveTextContent(/already exists/i)
    expect(resultKeyInput).toHaveValue('PYRITE')
  })

  it('deletes a question after confirming', async () => {
    render(<QuizAdmin />)
    await waitFor(() => expect(screen.getByText('What draws you in first?')).toBeInTheDocument())

    // Two "Delete" buttons exist (one per question row, one per result row); the
    // question row renders first in the DOM.
    const deleteButtons = screen.getAllByRole('button', { name: /^delete$/i })
    await userEvent.click(deleteButtons[0])
    await userEvent.click(screen.getByRole('button', { name: /^confirm$/i }))

    await waitFor(() => expect(quizApi.deleteQuizQuestion).toHaveBeenCalledWith(1))
    await waitFor(() => expect(quizApi.getAdminQuizConfig).toHaveBeenCalledTimes(2))
  })
})
