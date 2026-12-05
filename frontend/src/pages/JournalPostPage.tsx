import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { getBlogPost, type BlogPostDetail } from '../api/blog'
import { ApiClientError } from '../api/client'

export function JournalPostPage() {
  const { slug } = useParams<{ slug: string }>()
  const [post, setPost] = useState<BlogPostDetail | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!slug) return
    setPost(null)
    setError(null)
    getBlogPost(slug)
      .then(setPost)
      .catch((e) => {
        setError(e instanceof ApiClientError && e.status === 404 ? 'Article not found.' : 'Something went wrong loading this article.')
      })
  }, [slug])

  if (error) {
    return (
      <section className="bg-cream-bg text-on-surface min-h-[60vh] flex flex-col items-center justify-center gap-4">
        <p role="alert" className="text-error">{error}</p>
        <Link to="/journal" className="font-label-caps text-label-caps text-primary underline underline-offset-4">
          Back to the journal
        </Link>
      </section>
    )
  }

  if (!post) {
    return (
      <section className="bg-cream-bg text-on-surface min-h-[60vh]">
        <p className="text-secondary text-center py-section-gap">Loading…</p>
      </section>
    )
  }

  return (
    <section className="bg-cream-bg text-on-surface">
      <div className="max-w-3xl mx-auto px-margin-mobile md:px-margin-desktop py-section-gap">
        <Link
          to="/journal"
          className="font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300 mb-8 inline-block"
        >
          ← Back to the journal
        </Link>

        <span className="font-label-caps text-label-caps text-primary tracking-widest mb-4 block">
          {post.category}
        </span>
        <h1 className="font-display-lg text-display-lg text-on-surface mb-8">{post.title}</h1>

        {post.coverImageUrl && (
          <div className="aspect-[16/9] overflow-hidden rounded-lg mb-12 bg-surface-container-low">
            <img src={post.coverImageUrl} alt={post.title} className="w-full h-full object-cover" />
          </div>
        )}

        <div className="flex flex-col gap-6">
          {post.body.split('\n\n').map((paragraph, i) => (
            <p key={i} className="font-body-lg text-body-lg text-on-surface-variant leading-relaxed">
              {paragraph}
            </p>
          ))}
        </div>
      </div>
    </section>
  )
}
