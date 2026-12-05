import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { listBlogPosts, type BlogPostSummary } from '../api/blog'

export function JournalListPage() {
  const [posts, setPosts] = useState<BlogPostSummary[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    listBlogPosts({ size: 24 })
      .then((p) => setPosts(p.content))
      .catch(() => setError('Could not load the journal right now.'))
  }, [])

  return (
    <section className="bg-cream-bg text-on-surface min-h-[60vh]">
      <div className="max-w-6xl mx-auto px-margin-mobile md:px-margin-desktop py-section-gap">
        <span className="font-label-caps text-label-caps text-primary tracking-widest mb-4 block">
          THE JOURNAL
        </span>
        <h1 className="font-display-lg text-display-lg text-on-surface mb-16">Gems &amp; Soul</h1>

        {error && <p role="alert" className="text-error">{error}</p>}

        {posts && posts.length === 0 && <p className="text-secondary">No articles published yet.</p>}

        <div className="grid grid-cols-1 md:grid-cols-3 gap-x-8 gap-y-16">
          {posts?.map((post) => (
            <Link key={post.id} to={`/journal/${post.slug}`} className="group block">
              <div className="aspect-[4/3] overflow-hidden rounded-lg mb-6 bg-surface-container-low relative">
                {post.coverImageUrl && (
                  <img
                    src={post.coverImageUrl}
                    alt={post.title}
                    className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500"
                    loading="lazy"
                  />
                )}
                <span className="absolute top-4 left-4 bg-pearl-white/90 px-3 py-1 font-label-caps text-label-caps text-primary rounded-full">
                  {post.category}
                </span>
              </div>
              <h3 className="font-headline-md text-headline-md mb-2 group-hover:text-primary transition-colors">
                {post.title}
              </h3>
              <p className="font-body-md text-body-md text-secondary">{post.excerpt}</p>
            </Link>
          ))}
        </div>
      </div>
    </section>
  )
}
