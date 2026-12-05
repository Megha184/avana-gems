import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  getBestSellers,
  getCodVsPrepaid,
  getLowStock,
  getSalesTotals,
  getVisitorStats,
  type BestSeller,
  type LowStockItem,
  type PaymentSplit,
  type SalesTotals,
  type VisitorStats,
} from '../../api/admin/reports'
import { formatInr } from '../../lib/format'

type RangePreset = '7d' | '30d' | 'all'

function toIsoDate(d: Date): string {
  return d.toISOString().slice(0, 10)
}

function computeRange(preset: RangePreset): { from: string; to: string } {
  const now = new Date()
  const to = toIsoDate(now)
  if (preset === '7d') {
    const start = new Date(now)
    start.setUTCDate(start.getUTCDate() - 6)
    return { from: toIsoDate(start), to }
  }
  if (preset === '30d') {
    const start = new Date(now)
    start.setUTCDate(start.getUTCDate() - 29)
    return { from: toIsoDate(start), to }
  }
  return { from: '2025-01-01', to }
}

const CARD_CLASS = 'border border-outline-variant/30 bg-surface-container-low/40 p-5 rounded-lg'

/** Admin analytics dashboard: sales, visitors, payment split, best sellers, and low-stock alerts. */
export function ReportsDashboard() {
  const [preset, setPreset] = useState<RangePreset>('30d')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [sales, setSales] = useState<SalesTotals | null>(null)
  const [split, setSplit] = useState<PaymentSplit | null>(null)
  const [visitors, setVisitors] = useState<VisitorStats | null>(null)
  const [bestSellers, setBestSellers] = useState<BestSeller[]>([])
  const [lowStock, setLowStock] = useState<LowStockItem[]>([])

  useEffect(() => {
    let cancelled = false
    const { from, to } = computeRange(preset)
    setLoading(true)
    setError(null)

    Promise.all([
      getSalesTotals(from, to),
      getCodVsPrepaid(from, to),
      getVisitorStats(from, to),
      getBestSellers(from, to, { limit: 10 }),
      getLowStock(),
    ])
      .then(([s, p, v, b, l]) => {
        if (cancelled) return
        setSales(s)
        setSplit(p)
        setVisitors(v)
        setBestSellers(b)
        setLowStock(l)
      })
      .catch((e) => {
        if (!cancelled) setError(e instanceof Error ? e.message : 'Could not load analytics.')
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [preset])

  return (
    <section aria-label="Reports" className="space-y-8">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-headline-md text-headline-md text-primary">Store Analytics</h2>
          <p className="text-sm text-secondary mt-1">
            Track revenue, orders, website visitors, and items running low on stock.
          </p>
        </div>

        <div className="flex gap-2">
          {(
            [
              { id: '7d', label: 'Last 7 Days' },
              { id: '30d', label: 'Last 30 Days' },
              { id: 'all', label: 'All Time' },
            ] as const
          ).map((btn) => (
            <button
              key={btn.id}
              type="button"
              onClick={() => setPreset(btn.id)}
              className={`font-label-caps text-label-caps px-4 py-2 border transition-colors ${
                preset === btn.id
                  ? 'border-primary bg-primary text-on-primary'
                  : 'border-outline-variant/40 text-secondary hover:border-primary hover:text-primary'
              }`}
            >
              {btn.label}
            </button>
          ))}
        </div>
      </div>

      {error && (
        <p role="alert" className="text-error">
          {error}
        </p>
      )}

      {loading && !sales ? (
        <p className="text-secondary">Loading store analytics…</p>
      ) : (
        <>
          {/* KPI Summary Cards */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <div className={CARD_CLASS}>
              <p className="font-label-caps text-label-caps text-secondary">Total Revenue</p>
              <p className="font-headline-md text-2xl text-primary mt-2">
                {formatInr(sales?.revenue ?? 0)}
              </p>
              <p className="text-xs text-secondary mt-1">
                GST included: {formatInr(sales?.gstTotal ?? 0)}
              </p>
            </div>

            <div className={CARD_CLASS}>
              <p className="font-label-caps text-label-caps text-secondary">Confirmed Orders</p>
              <p className="font-headline-md text-2xl text-primary mt-2">
                {sales?.orderCount ?? 0}
              </p>
              <p className="text-xs text-secondary mt-1">
                Avg order: {formatInr(sales?.averageOrderValue ?? 0)}
              </p>
            </div>

            <div className={CARD_CLASS}>
              <p className="font-label-caps text-label-caps text-secondary">Website Visitors</p>
              <p className="font-headline-md text-2xl text-primary mt-2">
                {visitors?.uniqueVisitors ?? 0}
              </p>
              <p className="text-xs text-secondary mt-1">
                {visitors?.totalViews ?? 0} total views · {visitors?.todayViews ?? 0} today
              </p>
            </div>

            <div className={CARD_CLASS}>
              <p className="font-label-caps text-label-caps text-secondary">Payment Split</p>
              <p className="font-headline-md text-lg text-primary mt-2">
                Online: {split?.prepaidOrderCount ?? 0} ({formatInr(split?.prepaidRevenue ?? 0)})
              </p>
              <p className="text-xs text-secondary mt-1">
                COD: {split?.codOrderCount ?? 0} ({formatInr(split?.codRevenue ?? 0)})
              </p>
            </div>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-8">
            {/* Best Sellers */}
            <div className={CARD_CLASS}>
              <h3 className="font-label-caps text-label-caps text-primary mb-4">
                Top Selling Products
              </h3>
              {bestSellers.length === 0 ? (
                <p className="text-sm text-secondary">No recognized orders in this period yet.</p>
              ) : (
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-secondary border-b border-outline-variant/30">
                      <th className="pb-2">Product</th>
                      <th className="pb-2 text-right">Units</th>
                      <th className="pb-2 text-right">Revenue</th>
                    </tr>
                  </thead>
                  <tbody>
                    {bestSellers.map((row) => (
                      <tr key={row.productId} className="border-b border-outline-variant/15">
                        <td className="py-2 text-primary">{row.productName}</td>
                        <td className="py-2 text-right text-secondary">{row.totalQuantity}</td>
                        <td className="py-2 text-right text-primary font-medium">
                          {formatInr(row.totalRevenue)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>

            {/* Most Visited Pages */}
            <div className={CARD_CLASS}>
              <h3 className="font-label-caps text-label-caps text-primary mb-4">
                Most Visited Pages
              </h3>
              {!visitors || visitors.topPages.length === 0 ? (
                <p className="text-sm text-secondary">
                  No page views recorded yet—views appear here as visitors browse the store.
                </p>
              ) : (
                <table className="w-full text-sm">
                  <thead>
                    <tr className="text-left text-secondary border-b border-outline-variant/30">
                      <th className="pb-2">Page Path</th>
                      <th className="pb-2 text-right">Views</th>
                    </tr>
                  </thead>
                  <tbody>
                    {visitors.topPages.map((page) => (
                      <tr key={page.path} className="border-b border-outline-variant/15">
                        <td className="py-2 text-primary font-mono text-xs">{page.path}</td>
                        <td className="py-2 text-right text-secondary">{page.views}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </div>

          {/* Low Stock Alerts */}
          <div className={CARD_CLASS}>
            <div className="flex items-center justify-between mb-4">
              <h3 className="font-label-caps text-label-caps text-primary">
                Low Stock Alerts (5 or fewer left)
              </h3>
              <Link
                to="/admin/inventory"
                className="font-label-caps text-label-caps text-primary underline underline-offset-4 hover:opacity-70"
              >
                Manage Inventory →
              </Link>
            </div>
            {lowStock.length === 0 ? (
              <p className="text-sm text-secondary">All active products are well stocked.</p>
            ) : (
              <table className="w-full text-sm">
                <thead>
                  <tr className="text-left text-secondary border-b border-outline-variant/30">
                    <th className="pb-2">Product</th>
                    <th className="pb-2">Variant</th>
                    <th className="pb-2">SKU</th>
                    <th className="pb-2 text-right">Stock Left</th>
                  </tr>
                </thead>
                <tbody>
                  {lowStock.map((item) => (
                    <tr key={item.sku} className="border-b border-outline-variant/15">
                      <td className="py-2 text-primary">{item.productName}</td>
                      <td className="py-2 text-secondary">{item.variantLabel}</td>
                      <td className="py-2 font-mono text-xs text-secondary">{item.sku}</td>
                      <td className="py-2 text-right font-semibold text-error">{item.stockQty}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </>
      )}
    </section>
  )
}
