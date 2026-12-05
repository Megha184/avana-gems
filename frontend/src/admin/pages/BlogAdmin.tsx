import { useCallback, useEffect, useState, type FormEvent } from 'react'
import {
  createBlogPost,
  deleteBlogPost,
  listAdminBlogPosts,
  updateBlogPost,
  type AdminBlogPost,
  type BlogPostWriteRequest,
} from '../../api/admin/blog'
import { ApiClientError } from '../../api/client'

/**
 * Admin blog/journal page: create, edit, and delete articles via
 * /api/admin/blog. Server errors are shown with the form input preserved,
 * and the list is refetched after every successful mutation.
 */

interface FormState {
  slug: string
  title: string
  category: string
  excerpt: string
  body: string
  coverImageUrl: string
  active: boolean
}

const EMPTY_FORM: FormState = {
  slug: '',
  title: '',
  category: '',
  excerpt: '',
  body: '',
  coverImageUrl: '',
  active: true,
}

const slugify = (s: string) =>
  s.toLowerCase().trim().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '')

function toWriteRequest(form: FormState): BlogPostWriteRequest {
  return {
    slug: form.slug.trim(),
    title: form.title.trim(),
    category: form.category.trim(),
    excerpt: form.excerpt.trim(),
    body: form.body,
    coverImageUrl: form.coverImageUrl.trim() || null,
    active: form.active,
  }
}

const LABEL_CLASS = 'font-label-caps text-label-caps text-secondary block mb-1'
const INPUT_CLASS =
  'w-full border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300'
const TH_CLASS = 'font-label-caps text-label-caps text-secondary text-left px-3 py-2'
const TD_CLASS = 'px-3 py-2 text-primary border-t border-outline-variant/20'

export function BlogAdmin() {
  const [posts, setPosts] = useState<AdminBlogPost[]>([])
  const [loading, setLoading] = useState(true)
  const [listError, setListError] = useState<string | null>(null)
  const [form, setForm] = useState<FormState>(EMPTY_FORM)
  const [slugTouched, setSlugTouched] = useState(false)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [serverError, setServerError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)

  const refetch = useCallback(async () => {
    try {
      setPosts(await listAdminBlogPosts())
      setListError(null)
    } catch (e) {
      setListError(e instanceof ApiClientError ? e.message : 'Could not load blog posts.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void refetch()
  }, [refetch])

  const setField = (field: keyof FormState) => (value: string | boolean) => {
    setForm((prev) => ({ ...prev, [field]: value }))
  }

  const onTitle = (v: string) => {
    setField('title')(v)
    if (!slugTouched && editingId === null) setField('slug')(slugify(v))
  }

  const resetForm = () => {
    setForm(EMPTY_FORM)
    setSlugTouched(false)
    setEditingId(null)
    setServerError(null)
  }

  const startEdit = (post: AdminBlogPost) => {
    setEditingId(post.id)
    setSlugTouched(true)
    setServerError(null)
    setForm({
      slug: post.slug,
      title: post.title,
      category: post.category,
      excerpt: post.excerpt,
      body: post.body,
      coverImageUrl: post.coverImageUrl ?? '',
      active: post.active,
    })
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setServerError(null)
    setSubmitting(true)
    try {
      const req = toWriteRequest(form)
      if (editingId === null) {
        await createBlogPost(req)
        setNotice(`"${form.title}" was published.`)
      } else {
        await updateBlogPost(editingId, req)
        setNotice(`"${form.title}" was updated.`)
      }
      await refetch()
      resetForm()
    } catch (e) {
      setServerError(e instanceof ApiClientError ? e.message : 'Something went wrong. Please try again.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleDelete = async (post: AdminBlogPost) => {
    if (!window.confirm(`Delete "${post.title}"? This cannot be undone.`)) return
    setServerError(null)
    try {
      await deleteBlogPost(post.id)
      await refetch()
    } catch (e) {
      setServerError(e instanceof ApiClientError ? e.message : 'Could not delete this post.')
    }
  }

  return (
    <section aria-label="Blog">
      <h2 className="font-headline-md text-headline-md text-primary mb-6">Journal / Blog</h2>

      {notice && (
        <p className="mb-4 rounded-lg bg-emerald-accent/15 border border-emerald-accent/40 px-4 py-3 font-body-md text-sm text-on-surface">
          {notice}
        </p>
      )}

      <form onSubmit={handleSubmit} className="mb-10 max-w-3xl flex flex-col gap-4" noValidate>
        <h3 className="font-label-caps text-label-caps text-primary mb-2">
          {editingId === null ? 'New article' : `Editing: ${form.title}`}
        </h3>

        <div className="grid md:grid-cols-2 gap-4">
          <div>
            <label htmlFor="blog-title" className={LABEL_CLASS}>Title</label>
            <input id="blog-title" className={INPUT_CLASS} value={form.title} onChange={(e) => onTitle(e.target.value)} required />
          </div>
          <div>
            <label htmlFor="blog-slug" className={LABEL_CLASS}>Slug (URL)</label>
            <input
              id="blog-slug"
              className={INPUT_CLASS}
              value={form.slug}
              onChange={(e) => { setField('slug')(slugify(e.target.value)); setSlugTouched(true) }}
              required
            />
          </div>
          <div>
            <label htmlFor="blog-category" className={LABEL_CLASS}>Category</label>
            <input id="blog-category" className={INPUT_CLASS} value={form.category} onChange={(e) => setField('category')(e.target.value)} placeholder="e.g. MINDFULNESS" required />
          </div>
          <div>
            <label htmlFor="blog-cover" className={LABEL_CLASS}>Cover image URL (optional)</label>
            <input id="blog-cover" className={INPUT_CLASS} value={form.coverImageUrl} onChange={(e) => setField('coverImageUrl')(e.target.value)} placeholder="/collections/amethyst.jpg" />
          </div>
        </div>

        <div>
          <label htmlFor="blog-excerpt" className={LABEL_CLASS}>Excerpt</label>
          <input id="blog-excerpt" className={INPUT_CLASS} value={form.excerpt} onChange={(e) => setField('excerpt')(e.target.value)} required />
        </div>

        <div>
          <label htmlFor="blog-body" className={LABEL_CLASS}>Body (separate paragraphs with a blank line)</label>
          <textarea id="blog-body" className={INPUT_CLASS} rows={10} value={form.body} onChange={(e) => setField('body')(e.target.value)} required />
        </div>

        <label className="flex items-center gap-2">
          <input type="checkbox" checked={form.active} onChange={(e) => setField('active')(e.target.checked)} />
          <span className="font-body-md text-body-md text-on-surface">Published (visible on the storefront)</span>
        </label>

        {serverError && (
          <p role="alert" className="text-error">{serverError}</p>
        )}

        <div className="flex gap-4">
          <button
            type="submit"
            disabled={submitting}
            className="font-label-caps text-label-caps px-6 py-2 border border-primary text-primary hover:bg-primary hover:text-on-primary transition-colors duration-300 disabled:opacity-50"
          >
            {submitting ? 'Saving…' : editingId === null ? 'Publish article' : 'Save changes'}
          </button>
          {editingId !== null && (
            <button type="button" onClick={resetForm} className="font-label-caps text-label-caps px-6 py-2 text-secondary hover:text-primary transition-colors duration-300">
              Cancel
            </button>
          )}
        </div>
      </form>

      {loading ? (
        <p className="text-secondary">Loading articles…</p>
      ) : listError ? (
        <p role="alert" className="text-error">{listError}</p>
      ) : posts.length === 0 ? (
        <p className="text-secondary">No articles yet.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full border border-outline-variant/30">
            <thead>
              <tr>
                <th className={TH_CLASS}>Title</th>
                <th className={TH_CLASS}>Category</th>
                <th className={TH_CLASS}>Status</th>
                <th className={TH_CLASS}>Published</th>
                <th className={TH_CLASS}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {posts.map((post) => (
                <tr key={post.id}>
                  <td className={TD_CLASS}>{post.title}</td>
                  <td className={TD_CLASS}>{post.category}</td>
                  <td className={TD_CLASS}>{post.active ? 'Published' : 'Draft'}</td>
                  <td className={TD_CLASS}>{new Date(post.publishedAt).toLocaleDateString()}</td>
                  <td className={TD_CLASS}>
                    <div className="flex gap-3">
                      <button type="button" onClick={() => startEdit(post)} className="font-label-caps text-label-caps text-secondary hover:text-primary transition-colors duration-300">
                        Edit
                      </button>
                      <button type="button" onClick={() => void handleDelete(post)} className="font-label-caps text-label-caps text-error hover:opacity-70 transition-opacity duration-300">
                        Delete
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
