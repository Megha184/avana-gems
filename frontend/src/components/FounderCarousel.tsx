import { useState } from 'react'

const FOUNDER_IMAGES = ['/scenes/founder-2.jpg', '/scenes/founder-4.jpg']

export function FounderCarousel() {
  const [index, setIndex] = useState(0)

  return (
    <div className="w-full md:w-1/2 relative aspect-[4/5] overflow-hidden rounded-lg shadow-sm bg-surface-container-low group">
      {FOUNDER_IMAGES.map((src, i) => (
        <img
          key={src}
          src={src}
          alt="The founder of Avana Gems"
          className={`absolute inset-0 w-full h-full object-cover transition-opacity duration-500 ${
            i === index ? 'opacity-100' : 'opacity-0'
          }`}
          loading={i === 0 ? 'eager' : 'lazy'}
        />
      ))}

      <button
        type="button"
        onClick={() => setIndex((i) => (i - 1 + FOUNDER_IMAGES.length) % FOUNDER_IMAGES.length)}
        aria-label="Previous photo"
        className="absolute left-3 top-1/2 -translate-y-1/2 flex items-center justify-center w-9 h-9 rounded-full bg-white/80 text-on-surface opacity-0 group-hover:opacity-100 transition-opacity"
      >
        ‹
      </button>
      <button
        type="button"
        onClick={() => setIndex((i) => (i + 1) % FOUNDER_IMAGES.length)}
        aria-label="Next photo"
        className="absolute right-3 top-1/2 -translate-y-1/2 flex items-center justify-center w-9 h-9 rounded-full bg-white/80 text-on-surface opacity-0 group-hover:opacity-100 transition-opacity"
      >
        ›
      </button>

      <div className="absolute bottom-4 left-1/2 -translate-x-1/2 flex gap-2">
        {FOUNDER_IMAGES.map((src, i) => (
          <button
            key={src}
            type="button"
            onClick={() => setIndex(i)}
            aria-label={`Show photo ${i + 1}`}
            className={`w-2 h-2 rounded-full transition-colors ${i === index ? 'bg-white' : 'bg-white/50'}`}
          />
        ))}
      </div>
    </div>
  )
}
