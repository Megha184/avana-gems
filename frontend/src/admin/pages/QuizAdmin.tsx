import { useCallback, useEffect, useState } from 'react'
import {
  deleteQuizQuestion,
  deleteQuizResult,
  getAdminQuizConfig,
  listQuizSubmissions,
  upsertQuizQuestion,
  upsertQuizResult,
  type AdminQuestion,
  type AdminResult,
  type OptionWrite,
  type SubmissionDto,
} from '../../api/admin/quiz'
import { ApiClientError } from '../../api/client'

/**
 * Admin quiz page: manages quiz questions (with options), results, and shows
 * recent submissions via /api/admin/quiz. Client-side validation mirrors the
 * server write rules; server errors are shown with the form input preserved,
 * and the config is refetched after every successful mutation. Follows the
 * CouponsAdmin conventions for error/loading/empty states and field errors.
 */

const LABEL_CLASS = 'font-label-caps text-label-caps text-secondary block mb-1'
const INPUT_CLASS =
  'w-full border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300'
const TH_CLASS = 'font-label-caps text-label-caps text-secondary text-left px-3 py-2'
const TD_CLASS = 'px-3 py-2 text-primary border-t border-outline-variant/20'
const SUBMIT_BTN_CLASS =
  'font-label-caps text-label-caps px-6 py-2 border border-primary text-primary hover:bg-primary hover:text-on-primary transition-colors duration-300 disabled:opacity-50'
const CANCEL_BTN_CLASS =
  'font-label-caps text-label-caps px-6 py-2 text-secondary hover:text-primary transition-colors duration-300'
const LINK_BTN_CLASS =
  'font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300'
const DANGER_BTN_CLASS =
  'font-label-caps text-label-caps text-error hover:opacity-70 transition-opacity duration-300'

function bySortOrder<T extends { sortOrder: number }>(a: T, b: T): number {
  return a.sortOrder - b.sortOrder
}

// ---- Question form ---------------------------------------------------------

interface OptionFormState {
  label: string
  resultKey: string
  sortOrder: string
}

interface QuestionFormState {
  prompt: string
  sortOrder: string
  active: boolean
  options: OptionFormState[]
}

const EMPTY_OPTION: OptionFormState = { label: '', resultKey: '', sortOrder: '0' }
const EMPTY_QUESTION_FORM: QuestionFormState = {
  prompt: '',
  sortOrder: '0',
  active: true,
  options: [{ ...EMPTY_OPTION }],
}

interface QuestionErrors {
  prompt?: string
  options?: string
  optionFields?: Record<number, { label?: string; resultKey?: string }>
}

function validateQuestion(form: QuestionFormState): QuestionErrors {
  const errors: QuestionErrors = {}
  if (form.prompt.trim() === '') {
    errors.prompt = 'Prompt is required.'
  }
  if (form.options.length === 0) {
    errors.options = 'At least one option is required.'
  }
  const optionFields: Record<number, { label?: string; resultKey?: string }> = {}
  form.options.forEach((opt, i) => {
    const fieldErr: { label?: string; resultKey?: string } = {}
    if (opt.label.trim() === '') fieldErr.label = 'Label is required.'
    if (opt.resultKey.trim() === '') fieldErr.resultKey = 'Result key is required.'
    if (fieldErr.label || fieldErr.resultKey) optionFields[i] = fieldErr
  })
  if (Object.keys(optionFields).length > 0) errors.optionFields = optionFields
  return errors
}

function toQuestionOptions(form: QuestionFormState): OptionWrite[] {
  return form.options.map((opt) => ({
    label: opt.label.trim(),
    resultKey: opt.resultKey.trim(),
    sortOrder: Number(opt.sortOrder) || 0,
  }))
}

// ---- Result form -----------------------------------------------------------

interface ResultFormState {
  resultKey: string
  title: string
  description: string
  ctaLabel: string
  ctaHref: string
  imageUrl: string
  sortOrder: string
  active: boolean
}

const EMPTY_RESULT_FORM: ResultFormState = {
  resultKey: '',
  title: '',
  description: '',
  ctaLabel: '',
  ctaHref: '',
  imageUrl: '',
  sortOrder: '0',
  active: true,
}

interface ResultErrors {
  resultKey?: string
  title?: string
  description?: string
}

function validateResult(form: ResultFormState): ResultErrors {
  const errors: ResultErrors = {}
  if (form.resultKey.trim() === '') errors.resultKey = 'Result key is required.'
  if (form.title.trim() === '') errors.title = 'Title is required.'
  if (form.description.trim() === '') errors.description = 'Description is required.'
  return errors
}

const nullIfBlank = (v: string): string | null => (v.trim() === '' ? null : v.trim())

// ---- Component -------------------------------------------------------------

export function QuizAdmin() {
  const [questions, setQuestions] = useState<AdminQuestion[]>([])
  const [results, setResults] = useState<AdminResult[]>([])
  const [submissions, setSubmissions] = useState<SubmissionDto[]>([])
  const [configLoading, setConfigLoading] = useState(true)
  const [submissionsLoading, setSubmissionsLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)

  // Question form state
  const [qForm, setQForm] = useState<QuestionFormState>(EMPTY_QUESTION_FORM)
  const [qEditingId, setQEditingId] = useState<number | null>(null)
  const [qErrors, setQErrors] = useState<QuestionErrors>({})
  const [qServerError, setQServerError] = useState<string | null>(null)
  const [qSubmitting, setQSubmitting] = useState(false)
  const [qConfirmDelete, setQConfirmDelete] = useState<number | null>(null)

  // Result form state
  const [rForm, setRForm] = useState<ResultFormState>(EMPTY_RESULT_FORM)
  const [rEditing, setREditing] = useState(false)
  const [rErrors, setRErrors] = useState<ResultErrors>({})
  const [rServerError, setRServerError] = useState<string | null>(null)
  const [rSubmitting, setRSubmitting] = useState(false)
  const [rConfirmDelete, setRConfirmDelete] = useState<string | null>(null)

  const refetchConfig = useCallback(async () => {
    try {
      const config = await getAdminQuizConfig()
      setQuestions(config.questions)
      setResults(config.results)
      setLoadError(null)
    } catch (e) {
      setLoadError(e instanceof ApiClientError ? e.message : 'Could not load the quiz configuration.')
    } finally {
      setConfigLoading(false)
    }
  }, [])

  const refetchSubmissions = useCallback(async () => {
    try {
      setSubmissions(await listQuizSubmissions())
    } catch (e) {
      setLoadError(e instanceof ApiClientError ? e.message : 'Could not load submissions.')
    } finally {
      setSubmissionsLoading(false)
    }
  }, [])

  useEffect(() => {
    void refetchConfig()
    void refetchSubmissions()
  }, [refetchConfig, refetchSubmissions])

  // ---- Question handlers ---------------------------------------------------

  const resetQuestionForm = () => {
    setQForm(EMPTY_QUESTION_FORM)
    setQEditingId(null)
    setQErrors({})
    setQServerError(null)
  }

  const startEditQuestion = (question: AdminQuestion) => {
    setQEditingId(question.id)
    setQErrors({})
    setQServerError(null)
    setQForm({
      prompt: question.prompt,
      sortOrder: String(question.sortOrder),
      active: question.active,
      options: question.options
        .slice()
        .sort(bySortOrder)
        .map((opt) => ({
          label: opt.label,
          resultKey: opt.resultKey,
          sortOrder: String(opt.sortOrder),
        })),
    })
  }

  const setOptionField =
    (index: number, field: keyof OptionFormState) => (value: string) => {
      setQForm((prev) => ({
        ...prev,
        options: prev.options.map((opt, i) => (i === index ? { ...opt, [field]: value } : opt)),
      }))
    }

  const addOption = () => {
    setQForm((prev) => ({ ...prev, options: [...prev.options, { ...EMPTY_OPTION }] }))
  }

  const removeOption = (index: number) => {
    setQForm((prev) => ({ ...prev, options: prev.options.filter((_, i) => i !== index) }))
  }

  const handleQuestionSubmit = async (event: React.FormEvent) => {
    event.preventDefault()
    setQServerError(null)
    const errors = validateQuestion(qForm)
    setQErrors(errors)
    if (Object.keys(errors).length > 0) return
    setQSubmitting(true)
    try {
      await upsertQuizQuestion({
        id: qEditingId,
        prompt: qForm.prompt.trim(),
        sortOrder: Number(qForm.sortOrder) || 0,
        active: qForm.active,
        options: toQuestionOptions(qForm),
      })
      await refetchConfig()
      resetQuestionForm()
    } catch (e) {
      setQServerError(
        e instanceof ApiClientError ? e.message : 'Something went wrong. Please try again.',
      )
    } finally {
      setQSubmitting(false)
    }
  }

  const handleDeleteQuestion = async (id: number) => {
    setQServerError(null)
    setQConfirmDelete(null)
    try {
      await deleteQuizQuestion(id)
      await refetchConfig()
    } catch (e) {
      setQServerError(e instanceof ApiClientError ? e.message : 'Could not delete the question.')
    }
  }

  // ---- Result handlers -----------------------------------------------------

  const resetResultForm = () => {
    setRForm(EMPTY_RESULT_FORM)
    setREditing(false)
    setRErrors({})
    setRServerError(null)
  }

  const startEditResult = (result: AdminResult) => {
    setREditing(true)
    setRErrors({})
    setRServerError(null)
    setRForm({
      resultKey: result.resultKey,
      title: result.title,
      description: result.description,
      ctaLabel: result.ctaLabel ?? '',
      ctaHref: result.ctaHref ?? '',
      imageUrl: result.imageUrl ?? '',
      sortOrder: String(result.sortOrder),
      active: result.active,
    })
  }

  const setRField = (field: keyof ResultFormState) => (value: string) => {
    setRForm((prev) => ({ ...prev, [field]: value }))
  }

  const handleResultSubmit = async (event: React.FormEvent) => {
    event.preventDefault()
    setRServerError(null)
    const errors = validateResult(rForm)
    setRErrors(errors)
    if (Object.keys(errors).length > 0) return
    setRSubmitting(true)
    try {
      await upsertQuizResult({
        resultKey: rForm.resultKey.trim(),
        title: rForm.title.trim(),
        description: rForm.description.trim(),
        ctaLabel: nullIfBlank(rForm.ctaLabel),
        ctaHref: nullIfBlank(rForm.ctaHref),
        imageUrl: nullIfBlank(rForm.imageUrl),
        sortOrder: Number(rForm.sortOrder) || 0,
        active: rForm.active,
      })
      await refetchConfig()
      resetResultForm()
    } catch (e) {
      setRServerError(
        e instanceof ApiClientError ? e.message : 'Something went wrong. Please try again.',
      )
    } finally {
      setRSubmitting(false)
    }
  }

  const handleDeleteResult = async (resultKey: string) => {
    setRServerError(null)
    setRConfirmDelete(null)
    try {
      await deleteQuizResult(resultKey)
      await refetchConfig()
    } catch (e) {
      setRServerError(e instanceof ApiClientError ? e.message : 'Could not delete the result.')
    }
  }

  const sortedQuestions = questions.slice().sort(bySortOrder)
  const sortedResults = results.slice().sort(bySortOrder)

  return (
    <section aria-label="Quiz">
      <h2 className="font-headline-md text-headline-md text-primary mb-6">Quiz</h2>

      {loadError && (
        <p role="alert" className="text-error mb-6">
          {loadError}
        </p>
      )}

      {/* -------------------- Questions -------------------- */}
      <h3 className="font-label-caps text-label-caps text-primary mb-4">Questions</h3>

      <form onSubmit={handleQuestionSubmit} className="mb-8 max-w-3xl" noValidate>
        <h4 className="font-label-caps text-label-caps text-secondary mb-4">
          {qEditingId === null ? 'Add question' : `Editing question #${qEditingId}`}
        </h4>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="md:col-span-2">
            <label htmlFor="quiz-q-prompt" className={LABEL_CLASS}>
              Prompt
            </label>
            <input
              id="quiz-q-prompt"
              type="text"
              className={INPUT_CLASS}
              value={qForm.prompt}
              onChange={(e) => setQForm((prev) => ({ ...prev, prompt: e.target.value }))}
              aria-invalid={qErrors.prompt ? true : undefined}
              aria-describedby={qErrors.prompt ? 'quiz-q-prompt-error' : undefined}
            />
            {qErrors.prompt && (
              <p id="quiz-q-prompt-error" className="text-error text-sm mt-1">
                {qErrors.prompt}
              </p>
            )}
          </div>
          <div>
            <label htmlFor="quiz-q-sort" className={LABEL_CLASS}>
              Sort order
            </label>
            <input
              id="quiz-q-sort"
              type="number"
              step="1"
              className={INPUT_CLASS}
              value={qForm.sortOrder}
              onChange={(e) => setQForm((prev) => ({ ...prev, sortOrder: e.target.value }))}
            />
          </div>
          <div className="flex items-center gap-2 mt-6">
            <input
              id="quiz-q-active"
              type="checkbox"
              checked={qForm.active}
              onChange={(e) => setQForm((prev) => ({ ...prev, active: e.target.checked }))}
            />
            <label htmlFor="quiz-q-active" className={LABEL_CLASS + ' mb-0'}>
              Active
            </label>
          </div>
        </div>

        <div className="mt-6">
          <span className={LABEL_CLASS}>Options</span>
          {qErrors.options && (
            <p id="quiz-q-options-error" className="text-error text-sm mt-1">
              {qErrors.options}
            </p>
          )}
          {qForm.options.map((opt, i) => (
            <div key={i} className="grid grid-cols-1 md:grid-cols-3 gap-4 mb-4 items-start">
              <div>
                <label htmlFor={`quiz-opt-label-${i}`} className={LABEL_CLASS}>
                  Option label
                </label>
                <input
                  id={`quiz-opt-label-${i}`}
                  type="text"
                  className={INPUT_CLASS}
                  value={opt.label}
                  onChange={(e) => setOptionField(i, 'label')(e.target.value)}
                  aria-invalid={qErrors.optionFields?.[i]?.label ? true : undefined}
                />
                {qErrors.optionFields?.[i]?.label && (
                  <p className="text-error text-sm mt-1">{qErrors.optionFields[i].label}</p>
                )}
              </div>
              <div>
                <label htmlFor={`quiz-opt-key-${i}`} className={LABEL_CLASS}>
                  Result key
                </label>
                <input
                  id={`quiz-opt-key-${i}`}
                  type="text"
                  className={INPUT_CLASS}
                  value={opt.resultKey}
                  onChange={(e) => setOptionField(i, 'resultKey')(e.target.value)}
                  aria-invalid={qErrors.optionFields?.[i]?.resultKey ? true : undefined}
                />
                {qErrors.optionFields?.[i]?.resultKey && (
                  <p className="text-error text-sm mt-1">{qErrors.optionFields[i].resultKey}</p>
                )}
              </div>
              <div>
                <label htmlFor={`quiz-opt-sort-${i}`} className={LABEL_CLASS}>
                  Sort order
                </label>
                <div className="flex items-center gap-3">
                  <input
                    id={`quiz-opt-sort-${i}`}
                    type="number"
                    step="1"
                    className={INPUT_CLASS}
                    value={opt.sortOrder}
                    onChange={(e) => setOptionField(i, 'sortOrder')(e.target.value)}
                  />
                  <button
                    type="button"
                    onClick={() => removeOption(i)}
                    className={DANGER_BTN_CLASS + ' whitespace-nowrap'}
                  >
                    Remove
                  </button>
                </div>
              </div>
            </div>
          ))}
          <button type="button" onClick={addOption} className={LINK_BTN_CLASS}>
            + Add option
          </button>
        </div>

        {qServerError && (
          <p role="alert" className="text-error mt-4">
            {qServerError}
          </p>
        )}

        <div className="flex gap-4 mt-6">
          <button type="submit" disabled={qSubmitting} className={SUBMIT_BTN_CLASS}>
            {qEditingId === null ? 'Add question' : 'Save changes'}
          </button>
          {qEditingId !== null && (
            <button type="button" onClick={resetQuestionForm} className={CANCEL_BTN_CLASS}>
              Cancel
            </button>
          )}
        </div>
      </form>

      {configLoading ? (
        <p className="text-secondary mb-10">Loading questions…</p>
      ) : sortedQuestions.length === 0 ? (
        <p className="text-secondary mb-10">No questions yet.</p>
      ) : (
        <div className="overflow-x-auto mb-10">
          <table className="w-full border border-outline-variant/30">
            <thead>
              <tr>
                <th className={TH_CLASS}>Prompt</th>
                <th className={TH_CLASS}>Sort</th>
                <th className={TH_CLASS}>Status</th>
                <th className={TH_CLASS}>Options</th>
                <th className={TH_CLASS}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {sortedQuestions.map((question) => (
                <tr key={question.id}>
                  <td className={TD_CLASS}>{question.prompt}</td>
                  <td className={TD_CLASS}>{question.sortOrder}</td>
                  <td className={TD_CLASS}>{question.active ? 'Active' : 'Inactive'}</td>
                  <td className={TD_CLASS}>
                    <ul>
                      {question.options
                        .slice()
                        .sort(bySortOrder)
                        .map((opt) => (
                          <li key={opt.id}>
                            {opt.label} → {opt.resultKey}
                          </li>
                        ))}
                    </ul>
                  </td>
                  <td className={TD_CLASS}>
                    <div className="flex gap-3">
                      <button
                        type="button"
                        onClick={() => startEditQuestion(question)}
                        className={LINK_BTN_CLASS}
                      >
                        Edit
                      </button>
                      {qConfirmDelete === question.id ? (
                        <button
                          type="button"
                          onClick={() => void handleDeleteQuestion(question.id)}
                          className={DANGER_BTN_CLASS}
                        >
                          Confirm
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => setQConfirmDelete(question.id)}
                          className={DANGER_BTN_CLASS}
                        >
                          Delete
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* -------------------- Results -------------------- */}
      <h3 className="font-label-caps text-label-caps text-primary mb-4">Results</h3>

      <form onSubmit={handleResultSubmit} className="mb-8 max-w-3xl" noValidate>
        <h4 className="font-label-caps text-label-caps text-secondary mb-4">
          {rEditing ? `Editing result ${rForm.resultKey}` : 'Add result'}
        </h4>
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div>
            <label htmlFor="quiz-r-key" className={LABEL_CLASS}>
              Result key
            </label>
            <input
              id="quiz-r-key"
              type="text"
              className={INPUT_CLASS}
              value={rForm.resultKey}
              disabled={rEditing}
              onChange={(e) => setRField('resultKey')(e.target.value)}
              aria-invalid={rErrors.resultKey ? true : undefined}
              aria-describedby={rErrors.resultKey ? 'quiz-r-key-error' : undefined}
            />
            {rErrors.resultKey && (
              <p id="quiz-r-key-error" className="text-error text-sm mt-1">
                {rErrors.resultKey}
              </p>
            )}
          </div>
          <div>
            <label htmlFor="quiz-r-title" className={LABEL_CLASS}>
              Title
            </label>
            <input
              id="quiz-r-title"
              type="text"
              className={INPUT_CLASS}
              value={rForm.title}
              onChange={(e) => setRField('title')(e.target.value)}
              aria-invalid={rErrors.title ? true : undefined}
              aria-describedby={rErrors.title ? 'quiz-r-title-error' : undefined}
            />
            {rErrors.title && (
              <p id="quiz-r-title-error" className="text-error text-sm mt-1">
                {rErrors.title}
              </p>
            )}
          </div>
          <div className="md:col-span-2">
            <label htmlFor="quiz-r-desc" className={LABEL_CLASS}>
              Description
            </label>
            <textarea
              id="quiz-r-desc"
              className={INPUT_CLASS}
              rows={3}
              value={rForm.description}
              onChange={(e) => setRField('description')(e.target.value)}
              aria-invalid={rErrors.description ? true : undefined}
              aria-describedby={rErrors.description ? 'quiz-r-desc-error' : undefined}
            />
            {rErrors.description && (
              <p id="quiz-r-desc-error" className="text-error text-sm mt-1">
                {rErrors.description}
              </p>
            )}
          </div>
          <div>
            <label htmlFor="quiz-r-cta-label" className={LABEL_CLASS}>
              CTA label (optional)
            </label>
            <input
              id="quiz-r-cta-label"
              type="text"
              className={INPUT_CLASS}
              value={rForm.ctaLabel}
              onChange={(e) => setRField('ctaLabel')(e.target.value)}
            />
          </div>
          <div>
            <label htmlFor="quiz-r-cta-href" className={LABEL_CLASS}>
              CTA href (optional)
            </label>
            <input
              id="quiz-r-cta-href"
              type="text"
              className={INPUT_CLASS}
              value={rForm.ctaHref}
              onChange={(e) => setRField('ctaHref')(e.target.value)}
            />
          </div>
          <div>
            <label htmlFor="quiz-r-image" className={LABEL_CLASS}>
              Image URL (optional)
            </label>
            <input
              id="quiz-r-image"
              type="text"
              className={INPUT_CLASS}
              value={rForm.imageUrl}
              onChange={(e) => setRField('imageUrl')(e.target.value)}
            />
          </div>
          <div>
            <label htmlFor="quiz-r-sort" className={LABEL_CLASS}>
              Sort order
            </label>
            <input
              id="quiz-r-sort"
              type="number"
              step="1"
              className={INPUT_CLASS}
              value={rForm.sortOrder}
              onChange={(e) => setRField('sortOrder')(e.target.value)}
            />
          </div>
          <div className="flex items-center gap-2 mt-6">
            <input
              id="quiz-r-active"
              type="checkbox"
              checked={rForm.active}
              onChange={(e) => setRForm((prev) => ({ ...prev, active: e.target.checked }))}
            />
            <label htmlFor="quiz-r-active" className={LABEL_CLASS + ' mb-0'}>
              Active
            </label>
          </div>
        </div>

        {rServerError && (
          <p role="alert" className="text-error mt-4">
            {rServerError}
          </p>
        )}

        <div className="flex gap-4 mt-6">
          <button type="submit" disabled={rSubmitting} className={SUBMIT_BTN_CLASS}>
            {rEditing ? 'Save changes' : 'Add result'}
          </button>
          {rEditing && (
            <button type="button" onClick={resetResultForm} className={CANCEL_BTN_CLASS}>
              Cancel
            </button>
          )}
        </div>
      </form>

      {configLoading ? (
        <p className="text-secondary mb-10">Loading results…</p>
      ) : sortedResults.length === 0 ? (
        <p className="text-secondary mb-10">No results yet.</p>
      ) : (
        <div className="overflow-x-auto mb-10">
          <table className="w-full border border-outline-variant/30">
            <thead>
              <tr>
                <th className={TH_CLASS}>Result key</th>
                <th className={TH_CLASS}>Title</th>
                <th className={TH_CLASS}>Sort</th>
                <th className={TH_CLASS}>Status</th>
                <th className={TH_CLASS}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {sortedResults.map((result) => (
                <tr key={result.id}>
                  <td className={TD_CLASS}>{result.resultKey}</td>
                  <td className={TD_CLASS}>{result.title}</td>
                  <td className={TD_CLASS}>{result.sortOrder}</td>
                  <td className={TD_CLASS}>{result.active ? 'Active' : 'Inactive'}</td>
                  <td className={TD_CLASS}>
                    <div className="flex gap-3">
                      <button
                        type="button"
                        onClick={() => startEditResult(result)}
                        className={LINK_BTN_CLASS}
                      >
                        Edit
                      </button>
                      {rConfirmDelete === result.resultKey ? (
                        <button
                          type="button"
                          onClick={() => void handleDeleteResult(result.resultKey)}
                          className={DANGER_BTN_CLASS}
                        >
                          Confirm
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => setRConfirmDelete(result.resultKey)}
                          className={DANGER_BTN_CLASS}
                        >
                          Delete
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* -------------------- Submissions -------------------- */}
      <h3 className="font-label-caps text-label-caps text-primary mb-4">Recent submissions</h3>

      {submissionsLoading ? (
        <p className="text-secondary">Loading submissions…</p>
      ) : submissions.length === 0 ? (
        <p className="text-secondary">No submissions yet.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full border border-outline-variant/30">
            <thead>
              <tr>
                <th className={TH_CLASS}>Result key</th>
                <th className={TH_CLASS}>Email</th>
                <th className={TH_CLASS}>Submitted</th>
              </tr>
            </thead>
            <tbody>
              {submissions.map((submission) => (
                <tr key={submission.id}>
                  <td className={TD_CLASS}>{submission.resultKey}</td>
                  <td className={TD_CLASS}>{submission.email}</td>
                  <td className={TD_CLASS}>{new Date(submission.createdAt).toLocaleString()}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
