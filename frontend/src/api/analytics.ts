const VISITOR_KEY = 'avna_visitor_id'

function getOrCreateVisitorId(): string {
  try {
    const existing = localStorage.getItem(VISITOR_KEY)
    if (existing) return existing
    const id =
      typeof crypto !== 'undefined' && 'randomUUID' in crypto
        ? crypto.randomUUID()
        : `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
    localStorage.setItem(VISITOR_KEY, id)
    return id
  } catch {
    return 'anonymous'
  }
}

/** Records a lightweight page view on storefront routes (skips /admin). */
export function trackPageView(path: string): void {
  if (!path || path.startsWith('/admin')) return
  const visitorId = getOrCreateVisitorId()
  void fetch('/api/analytics/visit', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ path, visitorId }),
    keepalive: true,
  }).catch(() => {
    // Analytics must never interrupt browsing.
  })
}
