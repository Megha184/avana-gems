import { useCallback, useEffect, useState } from 'react'
import {
  deleteContentBlock,
  listContentBlocks,
  upsertContentBlock,
  type ContentBlockDto,
  type ContentBlockType,
} from '../../api/admin/content'
import { ApiClientError } from '../../api/client'

const LABEL_CLASS = 'font-label-caps text-label-caps text-secondary block mb-1'
const INPUT_CLASS =
  'w-full border border-outline-variant/40 bg-transparent px-3 py-2 text-primary focus:outline-none focus:border-primary transition-colors duration-300'

export function ContentBlocksEditor() {
  const [blocks, setBlocks] = useState<ContentBlockDto[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  const [blockKey, setBlockKey] = useState('')
  const [type, setType] = useState<ContentBlockType>('RICH_TEXT')
  const [sortOrder, setSortOrder] = useState('0')
  const [active, setActive] = useState(true)
  const [payloadText, setPayloadText] = useState('{"html": ""}')

  const load = useCallback(async () => {
    setLoading(true)
    try {
      setBlocks(await listContentBlocks())
      setError(null)
    } catch (e) {
      setError(e instanceof ApiClientError ? e.message : 'Could not load content blocks.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void load()
  }, [load])

  const applyPreset = (presetKey: string, presetType: ContentBlockType, payload: unknown) => {
    setBlockKey(presetKey)
    setType(presetType)
    setSortOrder('0')
    setActive(true)
    setPayloadText(JSON.stringify(payload, null, 2))
    setError(null)
  }

  const startEdit = (block: ContentBlockDto) => {
    setBlockKey(block.blockKey)
    setType(block.type)
    setSortOrder(String(block.sortOrder))
    setActive(block.active)
    setPayloadText(JSON.stringify(block.payload, null, 2))
    setError(null)
  }

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    if (!blockKey.trim()) {
      setError('Block key is required.')
      return
    }
    let parsedPayload: unknown
    try {
      parsedPayload = JSON.parse(payloadText)
    } catch {
      setError('Payload must be valid JSON.')
      return
    }
    setSaving(true)
    try {
      await upsertContentBlock({
        blockKey: blockKey.trim(),
        type,
        payload: parsedPayload,
        sortOrder: Number(sortOrder) || 0,
        active,
      })
      await load()
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Could not save content block.')
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async (key: string) => {
    if (!window.confirm(`Delete content block "${key}"?`)) return
    setError(null)
    try {
      await deleteContentBlock(key)
      await load()
    } catch (err) {
      setError(err instanceof ApiClientError ? err.message : 'Could not delete block.')
    }
  }

  return (
    <section aria-label="Content blocks" className="space-y-8">
      <div>
        <h2 className="font-headline-md text-headline-md text-primary">Content Blocks</h2>
        <p className="text-sm text-secondary mt-1">
          Edit storefront banners, founder story, testimonials, and FAQs without touching code.
        </p>
        <div className="flex flex-wrap gap-2 mt-4">
          <button
            type="button"
            onClick={() =>
              applyPreset('site.announcement', 'RICH_TEXT', {
                html: 'Use code <strong>WELCOME10</strong> for 10% off — Limited to first 15 orders',
              })
            }
            className="text-xs px-3 py-1.5 border border-outline-variant/40 text-secondary hover:border-primary hover:text-primary transition-colors"
          >
            + Top Promo Bar Preset
          </button>
          <button
            type="button"
            onClick={() =>
              applyPreset('home.founder', 'RICH_TEXT', {
                html: '<p>Handcrafted with intention in India.</p>',
              })
            }
            className="text-xs px-3 py-1.5 border border-outline-variant/40 text-secondary hover:border-primary hover:text-primary transition-colors"
          >
            + Founder Bio Preset
          </button>
          <button
            type="button"
            onClick={() =>
              applyPreset('home.testimonial.1', 'TESTIMONIAL', {
                author: 'Aarav S.',
                quote: 'The Rose Quartz bracelet arrived beautifully packed and feels genuine.',
                rating: 5,
              })
            }
            className="text-xs px-3 py-1.5 border border-outline-variant/40 text-secondary hover:border-primary hover:text-primary transition-colors"
          >
            + Testimonial Preset
          </button>
        </div>
      </div>

      <form onSubmit={handleSave} className="max-w-3xl space-y-4 border border-outline-variant/30 p-6 rounded-lg">
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <div>
            <label htmlFor="cb-key" className={LABEL_CLASS}>
              Block Key
            </label>
            <input
              id="cb-key"
              type="text"
              value={blockKey}
              onChange={(e) => setBlockKey(e.target.value)}
              placeholder="e.g. site.announcement"
              className={INPUT_CLASS}
            />
          </div>
          <div>
            <label htmlFor="cb-type" className={LABEL_CLASS}>
              Type
            </label>
            <select
              id="cb-type"
              value={type}
              onChange={(e) => setType(e.target.value as ContentBlockType)}
              className={INPUT_CLASS}
            >
              <option value="RICH_TEXT">RICH_TEXT</option>
              <option value="TESTIMONIAL">TESTIMONIAL</option>
              <option value="FAQ">FAQ</option>
              <option value="TRUST_STRIP">TRUST_STRIP</option>
            </select>
          </div>
          <div>
            <label htmlFor="cb-sort" className={LABEL_CLASS}>
              Sort Order
            </label>
            <input
              id="cb-sort"
              type="number"
              value={sortOrder}
              onChange={(e) => setSortOrder(e.target.value)}
              className={INPUT_CLASS}
            />
          </div>
        </div>

        <div>
          <label htmlFor="cb-payload" className={LABEL_CLASS}>
            Payload (JSON)
          </label>
          <textarea
            id="cb-payload"
            rows={5}
            value={payloadText}
            onChange={(e) => setPayloadText(e.target.value)}
            className={`${INPUT_CLASS} font-mono text-xs`}
          />
        </div>

        <label className="flex items-center gap-3 cursor-pointer">
          <input
            type="checkbox"
            checked={active}
            onChange={(e) => setActive(e.target.checked)}
            className="w-4 h-4 rounded border-outline-variant text-primary focus:ring-primary"
          />
          <span className="text-sm text-primary">Published (visible on storefront)</span>
        </label>

        {error && (
          <p role="alert" className="text-error text-sm">
            {error}
          </p>
        )}

        <button
          type="submit"
          disabled={saving}
          className="font-label-caps text-label-caps px-6 py-2 border border-primary text-primary hover:bg-primary hover:text-on-primary transition-colors disabled:opacity-50"
        >
          {saving ? 'Saving…' : 'Save Block'}
        </button>
      </form>

      {loading ? (
        <p className="text-secondary">Loading content blocks…</p>
      ) : blocks.length === 0 ? (
        <p className="text-secondary">No content blocks yet. Use a preset above to create one.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full border border-outline-variant/30 text-sm">
            <thead>
              <tr>
                <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">Key</th>
                <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">Type</th>
                <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">Status</th>
                <th className="font-label-caps text-label-caps text-secondary text-left px-3 py-2">Actions</th>
              </tr>
            </thead>
            <tbody>
              {blocks.map((block) => (
                <tr key={block.blockKey}>
                  <td className="px-3 py-2 font-mono text-xs text-primary border-t border-outline-variant/20">
                    {block.blockKey}
                  </td>
                  <td className="px-3 py-2 text-secondary border-t border-outline-variant/20">{block.type}</td>
                  <td className="px-3 py-2 border-t border-outline-variant/20">
                    <span
                      className={`text-xs px-2 py-0.5 rounded-full ${
                        block.active ? 'bg-primary/10 text-primary' : 'bg-outline-variant/20 text-secondary'
                      }`}
                    >
                      {block.active ? 'Published' : 'Draft'}
                    </span>
                  </td>
                  <td className="px-3 py-2 border-t border-outline-variant/20">
                    <div className="flex gap-3">
                      <button
                        type="button"
                        onClick={() => startEdit(block)}
                        className="font-label-caps text-label-caps text-secondary hover:text-primary"
                      >
                        Edit
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleDelete(block.blockKey)}
                        className="font-label-caps text-label-caps text-error hover:opacity-70"
                      >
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
