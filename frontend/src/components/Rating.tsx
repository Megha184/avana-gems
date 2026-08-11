const MAX_STARS = 5

export function Rating({ value, count }: { value: number; count: number }) {
  if (count === 0) return null
  const filledStars = Math.round(value)
  return (
    <div
      className="flex items-center gap-1.5"
      aria-label={`Rated ${value} out of 5 from ${count} reviews`}
    >
      <div className="flex" aria-hidden="true">
        {Array.from({ length: MAX_STARS }, (_, i) => {
          const filled = i < filledStars
          return (
            <span
              key={i}
              className={`material-symbols-outlined text-base ${
                filled ? 'text-primary-container' : 'text-outline-variant'
              }`}
              style={filled ? { fontVariationSettings: "'FILL' 1" } : undefined}
            >
              star
            </span>
          )
        })}
      </div>
      <span className="font-label-caps text-on-surface-variant">
        {value} ({count})
      </span>
    </div>
  )
}
