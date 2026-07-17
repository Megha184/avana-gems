export function Rating({ value, count }: { value: number; count: number }) {
  if (count === 0) return null
  return (
    <span className="rating" aria-label={`Rated ${value} out of 5 from ${count} reviews`}>
      ★ {value} <span className="rating-count">({count})</span>
    </span>
  )
}
