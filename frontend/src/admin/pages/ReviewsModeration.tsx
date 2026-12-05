import { useCallback, useEffect, useState } from 'react'
import { listReviews, moderateReview, type ReviewDto, type ReviewStatus } from '../../api/admin/reviews'
import { ApiClientError } from '../../api/client'

const STATUS_TABS: ReviewStatus[] = ['PENDING', 'APPROVED', 'REJECTED']

export function ReviewsModeration() {
  const [status, setStatus] = useState<ReviewStatus>('PENDING')
  const [reviews, setReviews] = useState<ReviewDto[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [actingId, setActingId] = useState<number | null>(null)

  const load = useCallback(async (filter: ReviewStatus) => {
    setLoading(true)
    setError(null)
    try {
      const page = await listReviews({ status: filter, size: 50 })
      setReviews(page.content)
    } catch (e) {
      setError(e instanceof ApiClientError ? e.message : 'Could not load reviews.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void load(status)
  }, [status, load])

  const handleDecision = async (id: number, decision: 'APPROVED' | 'REJECTED') => {
    setActingId(id)
    setError(null)
    try {
      await moderateReview(id, decision)
      await load(status)
    } catch (e) {
      setError(e instanceof ApiClientError ? e.message : 'Could not update review.')
    } finally {
      setActingId(null)
    }
  }

  return (
    <section aria-label="Review moderation" className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-headline-md text-headline-md text-primary">Review Moderation</h2>
          <p className="text-sm text-secondary mt-1">
            Approve or reject customer reviews before they appear on product pages.
          </p>
        </div>

        <div className="flex gap-2">
          {STATUS_TABS.map((tab) => (
            <button
              key={tab}
              type="button"
              onClick={() => setStatus(tab)}
              className={`font-label-caps text-label-caps px-4 py-2 border transition-colors ${
                status === tab
                  ? 'border-primary bg-primary text-on-primary'
                  : 'border-outline-variant/40 text-secondary hover:border-primary hover:text-primary'
              }`}
            >
              {tab}
            </button>
          ))}
        </div>
      </div>

      {error && (
        <p role="alert" className="text-error">
          {error}
        </p>
      )}

      {loading ? (
        <p className="text-secondary">Loading reviews…</p>
      ) : reviews.length === 0 ? (
        <p className="text-secondary">No {status.toLowerCase()} reviews.</p>
      ) : (
        <div className="space-y-4">
          {reviews.map((review) => (
            <div
              key={review.id}
              className="border border-outline-variant/30 bg-surface-container-low/40 p-5 rounded-lg flex flex-col sm:flex-row sm:items-start sm:justify-between gap-4"
            >
              <div className="space-y-1.5">
                <div className="flex items-center gap-3 flex-wrap">
                  <span className="text-primary font-semibold">
                    {'★'.repeat(review.rating)}
                    {'☆'.repeat(Math.max(0, 5 - review.rating))}
                  </span>
                  <span className="text-xs text-secondary">
                    Product #{review.productId} · Order #{review.orderId}
                  </span>
                  <span className="text-xs text-secondary">
                    {new Date(review.createdAt).toLocaleDateString()}
                  </span>
                </div>
                {review.title && <h3 className="font-semibold text-primary">{review.title}</h3>}
                {review.body && <p className="text-sm text-on-surface-variant">{review.body}</p>}
              </div>

              {review.status === 'PENDING' && (
                <div className="flex gap-2 shrink-0">
                  <button
                    type="button"
                    disabled={actingId === review.id}
                    onClick={() => void handleDecision(review.id, 'APPROVED')}
                    className="font-label-caps text-label-caps px-4 py-2 border border-primary text-primary hover:bg-primary hover:text-on-primary transition-colors disabled:opacity-50"
                  >
                    Approve
                  </button>
                  <button
                    type="button"
                    disabled={actingId === review.id}
                    onClick={() => void handleDecision(review.id, 'REJECTED')}
                    className="font-label-caps text-label-caps px-4 py-2 border border-error text-error hover:bg-error hover:text-white transition-colors disabled:opacity-50"
                  >
                    Reject
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </section>
  )
}
